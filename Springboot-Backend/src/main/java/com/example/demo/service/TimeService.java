package com.example.demo.service;

import com.example.demo.dto.response.TimeStateDTO;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.YearMonth;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Única fuente del tiempo de negocio. El reloj solo vive en memoria y reinicia con el proceso.
 * Fuera del avance devuelve la hora real más el desfase acumulado de los avances terminados.
 */
@Service
public class TimeService {
    private static final ZoneId APPLICATION_ZONE = ZoneId.of("America/Bogota");
    private final ApplicationEventPublisher events;
    // Guarda el adelanto total frente a la hora real. No se persiste y empieza en cero al reiniciar.
    private Duration accumulatedAdvance = Duration.ZERO;
    private LocalDateTime base = LocalDateTime.now(APPLICATION_ZONE);
    private LocalDateTime target;
    private LocalDateTime start;
    private boolean advancing;
    private String error;

    public TimeService(ApplicationEventPublisher events) {
        this.events = events;
    }

    /** Solicita al coordinador iniciar el ciclo rápido. No transporta datos financieros ni crea una tarea por día. */
    public record AdvanceRequested() { }

    // synchronized protege cada lectura o cambio de la base frente a peticiones HTTP y al coordinador.
    // Entre pasos o ante un error entrega la base. Fuera del avance suma el desfase a la hora real consultada.
    public synchronized LocalDateTime getCurrentDateTime() {
        return advancing || error != null ? base : LocalDateTime
            .now(APPLICATION_ZONE)
            .plus(accumulatedAdvance);
    }

    public LocalDate getCurrentDate() {
        return getCurrentDateTime().toLocalDate();
    }

    public YearMonth getCurrentYearMonth() {
        return YearMonth.from(getCurrentDateTime());
    }

    /** Selecciona un destino futuro sin alterar el contexto de los usuarios ni cancelar sus operaciones. */
    public TimeStateDTO advanceTo(LocalDateTime destination) {
        TimeStateDTO initialState;
        synchronized (this) {
            if (advancing) {
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The application clock is already advancing."
                );
            }
            LocalDateTime now = getCurrentDateTime();
            if (destination == null || !destination.isAfter(now)) {
                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Choose a future date and time."
                );
            }
            base = now;
            start = now;
            target = destination;
            advancing = true;
            error = null;
            initialState = state();
        }
        // Spring entrega el evento al coordinador después de liberar este bloqueo para evitar un orden de locks inverso.
        // El coordinador programa el avance y la petición puede responder sin esperar a recorrer el intervalo.
        events.publishEvent(new AdvanceRequested());
        return initialState;
    }

    /** Cada paso llega a la siguiente medianoche o al destino si este ocurre antes. */
    public synchronized LocalDateTime nextStep() {
        if (!advancing || error != null) {
            return null;
        }
        LocalDateTime next = base
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay();
        if (next.isAfter(target)) {
            next = target;
        }
        base = next;
        return next;
    }

    /** Solo se termina después de confirmar los eventos que coinciden con el destino. */
    public synchronized void completeStep() {
        if (advancing && base.equals(target)) {
            // El desfase se mide frente a la hora real al terminar, incluyendo los avances anteriores una sola vez.
            // Así la lectura siguiente continúa desde el destino sin contar como tiempo virtual lo que tardó el procesamiento.
            accumulatedAdvance = Duration.between(LocalDateTime.now(APPLICATION_ZONE), base);
            advancing = false;
        }
    }

    /** Congela la base virtual cuando falla un evento. Otro avance puede reintentar los días pendientes. */
    public synchronized void reportFailure() {
        base = getCurrentDateTime();
        error = "Time processing failed. Retry the advance to resume pending events.";
        advancing = false;
    }

    /** Porcentaje del intervalo virtual recorrido. No estima segundos reales restantes ni confirma eventos pendientes. */
    public synchronized TimeStateDTO state() {
        double progress = 0;
        if (target != null && start != null) {
            double duration = Duration
                .between(
                start,
                target
            )
                .toMillis();
            // Se usan las mismas unidades en ambos intervalos y se limita el resultado al rango de la barra.
            progress = Math.min(
                100,
                Math.max(
                    0,
                    Duration
                        .between(
                        start,
                        getCurrentDateTime()
                    )
                        .toMillis() * 100.0 / duration
                )
            );
        }
        return new TimeStateDTO(
            getCurrentDateTime(),
            target,
            advancing,
            progress,
            error,
            // TimeController agrega la festividad pública. Aquí solo se describe el reloj.
            null
        );
    }
}
