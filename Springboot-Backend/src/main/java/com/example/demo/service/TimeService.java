package com.example.demo.service;

import com.example.demo.dto.TimeState;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.YearMonth;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Única fuente del tiempo de negocio. El reloj solo vive en memoria y reinicia con el proceso.
 * Fuera de la aceleración usa tiempo monotónico transcurrido desde la última base virtual.
 */
@Service
public class TimeService {
    // 30 días × 86 400 segundos ÷ 50 ciclos nominales por segundo da 51 840 segundos por bloque.
    // Es un objetivo máximo nominal. Las medianoches y el tiempo de las transacciones reducen la velocidad efectiva.
    private static final long VIRTUAL_SECONDS_PER_STEP = 51_840;
    private LocalDateTime base = LocalDateTime.now(ZoneId.of("America/Bogota"));
    // nanoTime mide duración transcurrida y no una fecha. Evita depender de cambios del reloj del sistema.
    private long baseNanos = System.nanoTime();
    private LocalDateTime target;
    private LocalDateTime start;
    private boolean advancing;
    private String error;

    // synchronized protege cada lectura o cambio de la base frente a peticiones HTTP y al coordinador.
    // En aceleración devuelve el último paso. Fuera de ella añade a la base virtual el tiempo real transcurrido.
    public synchronized LocalDateTime getCurrentDateTime() {
        return advancing || error != null ? base : base.plusNanos(System.nanoTime() - baseNanos);
    }

    public LocalDate getCurrentDate() {
        return getCurrentDateTime().toLocalDate();
    }

    public YearMonth getCurrentYearMonth() {
        return YearMonth.from(getCurrentDateTime());
    }

    /** Selecciona un destino futuro sin alterar el contexto de los usuarios ni cancelar sus operaciones. */
    public synchronized TimeState advanceTo(LocalDateTime destination) {
        if (advancing) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The application clock is already advancing.");
        }
        LocalDateTime now = getCurrentDateTime();
        if (destination == null || !destination.isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a future date and time.");
        }
        base = now;
        start = now;
        target = destination;
        advancing = true;
        error = null;
        return state();
    }

    /** Avanza como máximo un bloque, deteniéndose exactamente en la siguiente medianoche. */
    public synchronized LocalDateTime nextStep() {
        if (!advancing || error != null) {
            return null;
        }
        LocalDateTime next = base.plusSeconds(VIRTUAL_SECONDS_PER_STEP);
        LocalDateTime midnight = base.toLocalDate().plusDays(1).atStartOfDay();
        if (next.isAfter(midnight)) {
            next = midnight;
        }
        if (next.isAfter(target)) {
            next = target;
        }
        base = next;
        return next;
    }

    /** Solo se termina después de confirmar los eventos que coinciden con el destino. */
    public synchronized void completeStep() {
        if (advancing && base.equals(target)) {
            advancing = false;
            // Reinicia la referencia de duración para seguir a velocidad normal desde el destino, sin sumar la simulación.
            baseNanos = System.nanoTime();
        }
    }

    /** Congela la base virtual cuando falla un evento. Otro avance puede reintentar los días pendientes. */
    public synchronized void reportFailure() {
        error = "Time processing failed. Retry the advance to resume pending events.";
        advancing = false;
        baseNanos = System.nanoTime();
    }

    /** Porcentaje del intervalo virtual recorrido. No estima segundos reales restantes ni confirma eventos pendientes. */
    public synchronized TimeState state() {
        double progress = 0;
        if (target != null && start != null) {
            double duration = Duration.between(start, target).toMillis();
            // Se usan las mismas unidades en ambos intervalos y se limita el resultado al rango de la barra.
            progress = Math.min(100, Math.max(0, Duration.between(start, getCurrentDateTime()).toMillis() * 100.0 / duration));
        }
        return new TimeState(getCurrentDateTime(), target, advancing, progress, error);
    }
}
