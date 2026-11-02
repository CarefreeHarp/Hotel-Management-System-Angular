package com.example.demo.service;

import com.example.demo.repository.SubscriptionRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Coordina tiempo y eventos sin una transacción global. Cada llamada al servicio confirma su
 * transacción antes de continuar. No bloquea formularios ni ejecuta check-in/check-out automáticos.
 */
@Component
@Profile("default")
public class TimeCoordinator {
    private static final Logger LOGGER = LoggerFactory.getLogger(TimeCoordinator.class);
    private final TimeService time;
    private final SubscriptionRepository subscriptions;
    private final SubscriptionService processor;
    private LocalDate processedDay;

    public TimeCoordinator(TimeService time, SubscriptionRepository subscriptions, SubscriptionService processor) {
        this.time = time;
        this.subscriptions = subscriptions;
        this.processor = processor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initialize() {
        // El coordinador arranca después de DataLoader. En pruebas no existe este componente periódico.
        processedDay = time.getCurrentDate();
    }

    // fixedDelay espera 20 ms después de terminar tick. No exige completar el procesamiento en 20 ms.
    @Scheduled(fixedDelay = 20)
    public void tick() {
        if (processedDay == null || time.state().error() != null) {
            return;
        }
        try {
            processDaysThrough(time.getCurrentDate());
            LocalDateTime next = time.nextStep();
            if (next != null) {
                processDaysThrough(next.toLocalDate());
                time.completeStep();
            }
        } catch (RuntimeException error) {
            LOGGER.error("Could not process application time", error);
            time.reportFailure();
        }
    }

    private void processDaysThrough(LocalDate day) {
        while (processedDay.isBefore(day)) {
            LocalDate nextDay = processedDay.plusDays(1);
            for (Integer clientId : subscriptions.findDueClientIds(nextDay)) {
                // La llamada pasa por el servicio transaccional de Spring. Regresa tras el commit o lanza el fallo.
                // No se inicia el siguiente cliente ni el siguiente día mientras esta llamada está ejecutándose.
                processor.processSubscription(clientId, nextDay);
            }
            // Solo se marca el día completo después de finalizar todas sus transacciones.
            processedDay = nextDay;
        }
    }
}
