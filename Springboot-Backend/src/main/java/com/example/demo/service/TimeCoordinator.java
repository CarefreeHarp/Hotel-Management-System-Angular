package com.example.demo.service;

import com.example.demo.dto.response.TimeStateDTO;
import com.example.demo.repository.SubscriptionRepository;
import com.example.demo.service.interfaces.ReservationService;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.ScheduledFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Coordina tiempo y eventos sin una transacción global. Cada llamada al servicio confirma su
 * transacción antes de continuar. No bloquea formularios ni ejecuta check-in/check-out automáticos.
 */
@Component
@Profile({"default", "postgres"})
public class TimeCoordinator {
    private static final Logger LOGGER = LoggerFactory.getLogger(TimeCoordinator.class);
    private final TimeService time;
    private final SubscriptionRepository subscriptions;
    private final SubscriptionService processor;
    private final ReservationService reservations;
    private final DailyNotificationService reminders;
    private final TaskScheduler scheduler;
    private ScheduledFuture<?> advanceTask;
    private LocalDate processedDay;

    public TimeCoordinator(TimeService time, SubscriptionRepository subscriptions, SubscriptionService processor,
            ReservationService reservations, DailyNotificationService reminders, TaskScheduler scheduler) {
        this.time = time;
        this.subscriptions = subscriptions;
        this.processor = processor;
        this.reservations = reservations;
        this.reminders = reminders;
        this.scheduler = scheduler;
    }

    @EventListener(ApplicationReadyEvent.class)
    public synchronized void initialize() {
        // El coordinador arranca después de DataLoader. En pruebas no existe este componente periódico.
        processedDay = time.getCurrentDate();
        // Reconcilia también las reservas de demostración cuya salida ya pasó al arrancar.
        reservations.markNoShows(processedDay);
        // Los recordatorios del día de arranque muestran avisos desde el primer acceso a la demostración.
        reminders.remind(processedDay);
    }

    // La revisión normal espera un segundo desde el final de la anterior. Durante el avance se encarga el ciclo rápido.
    @Scheduled(fixedDelay = 1000)
    public synchronized void tick() {
        if (processedDay == null || time
            .state()
            .advancing() || time
            .state()
            .error() != null) {
            return;
        }
        try {
            processDaysThrough(time.getCurrentDate());
        } catch (RuntimeException error) {
            LOGGER.error("Could not process application time", error);
            time.reportFailure();
        }
    }

    /** Crea una única tarea rápida al solicitar un avance. En reposo no existe un ciclo de 20 ms. */
    @EventListener(TimeService.AdvanceRequested.class)
    public synchronized void startAdvance() {
        stopAdvance();
        // Se reutiliza el planificador de Spring. Espera 20 ms después de cada paso, sin superponer transacciones.
        advanceTask = scheduler.scheduleWithFixedDelay(this::advanceClock, Duration.ofMillis(20));
    }

    /** Recorre un paso y confirma sus medianoches antes del siguiente. El mismo bloqueo serializa la revisión normal. */
    public synchronized void advanceClock() {
        if (processedDay == null) {
            return;
        }
        if (!time
            .state()
            .advancing()) {
            stopAdvance();
            return;
        }
        try {
            processDaysThrough(time.getCurrentDate());
            LocalDateTime next = time.nextStep();
            if (next != null) {
                processDaysThrough(next.toLocalDate());
                time.completeStep();
            }
            if (!time
                .state()
                .advancing()) {
                stopAdvance();
            }
        } catch (RuntimeException error) {
            LOGGER.error("Could not process application time", error);
            time.reportFailure();
            stopAdvance();
        }
    }

    /** Cancela ejecuciones futuras sin interrumpir la transacción del paso que acaba de terminar. */
    private void stopAdvance() {
        if (advanceTask != null) {
            advanceTask.cancel(false);
            advanceTask = null;
        }
    }

    private void processDaysThrough(LocalDate day) {
        while (processedDay.isBefore(day)) {
            LocalDate nextDay = processedDay.plusDays(1);
            // Cierra las inasistencias al llegar el día de salida. El servicio confirma antes de procesar los cobros.
            reservations.markNoShows(nextDay);
            for (Integer clientId : subscriptions.findDueClientIds(nextDay)) {
                // La llamada pasa por el servicio transaccional de Spring. Regresa tras el commit o lanza el fallo.
                // No se inicia el siguiente cliente ni el siguiente día mientras esta llamada está ejecutándose.
                processor.processSubscription(clientId, nextDay);
            }
            // Los recordatorios van al final y en una sola transacción: un reintento del día no los duplica.
            if (remindersDue(nextDay)) {
                reminders.remind(nextDay);
            }
            // Solo se marca el día completo después de finalizar todas sus transacciones.
            processedDay = nextDay;
        }
    }

    /**
     * Durante un avance de Control time solo el día de destino recibe recordatorios: los de los días
     * intermedios ya habrían vencido al terminar. Los cambios reales de esos días sí se avisan.
     */
    private boolean remindersDue(LocalDate day) {
        TimeStateDTO state = time.state();
        return !state.advancing() || state.targetDateTime() == null || !day.isBefore(state
            .targetDateTime()
            .toLocalDate());
    }
}
