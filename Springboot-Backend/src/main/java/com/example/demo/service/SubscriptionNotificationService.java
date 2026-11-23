package com.example.demo.service;

import com.example.demo.entities.Client;
import com.example.demo.entities.Notification;
import com.example.demo.entities.Subscription;
import com.example.demo.entities.enums.NotificationType;
import com.example.demo.entities.enums.SubscriptionStatus;
import com.example.demo.repository.SubscriptionRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Avisos de AtlanPlus+ para el cliente (C15 a C21). Se crean en la misma transacción que el cambio del plan. */
@Service
@Transactional
public class SubscriptionNotificationService {
    private final NotificationService notifications;
    private final SubscriptionRepository subscriptions;

    public SubscriptionNotificationService(NotificationService notifications, SubscriptionRepository subscriptions) {
        this.notifications = notifications;
        this.subscriptions = subscriptions;
    }

    /** C15: el beneficio ya está activo y se informa la primera renovación. */
    public void started(Client client, Subscription subscription) {
        notifications.notifyClient(client, plan(NotificationType.SUBSCRIPTION_STARTED, subscription
            .getRenewalDate()
            .atStartOfDay()));
    }

    /** C17: cobro mensual aprobado, automático o pagado durante la gracia. La fecha es la siguiente renovación. */
    public void renewed(Client client, Subscription subscription) {
        notifications.notifyClient(client, plan(NotificationType.SUBSCRIPTION_RENEWED, subscription
            .getRenewalDate()
            .atStartOfDay()));
    }

    /** C18: el plan queda atrasado. La fecha es el fin de las 72 horas de gracia desde el cobro de medianoche. */
    public void paymentRejected(Client client, LocalDate dueDate) {
        notifications.notifyClient(client, plan(NotificationType.SUBSCRIPTION_PAYMENT_REJECTED, deadline(dueDate)));
    }

    /** C20: baja automática por falta de pago. */
    public void expired(Client client) {
        notifications.notifyClient(client, plan(NotificationType.SUBSCRIPTION_EXPIRED, null));
    }

    /** C21: cancelación voluntaria de un plan al día. */
    public void cancelled(Client client) {
        notifications.notifyClient(client, plan(NotificationType.SUBSCRIPTION_CANCELLED, null));
    }

    /** Medianoche: C16 tres días antes de renovar y C19 al empezar el último día de gracia. */
    public void dailyReminders(LocalDate day) {
        for (Subscription subscription : subscriptions.findByStatusAndRenewalDate(SubscriptionStatus.UP_TO_DATE, day.plusDays(3))) {
            notifications.notifyClient(subscription.getClient(), plan(NotificationType.SUBSCRIPTION_RENEWAL_SOON, subscription
                .getRenewalDate()
                .atStartOfDay()));
        }
        // El cobro falló a medianoche del vencimiento. Dos días después quedan las últimas 24 horas de gracia.
        for (Subscription subscription : subscriptions.findByStatusAndRenewalDate(SubscriptionStatus.DELAYED, day.minusDays(2))) {
            notifications.notifyClient(subscription.getClient(), plan(NotificationType.SUBSCRIPTION_LAST_DAY, deadline(subscription.getRenewalDate())));
        }
    }

    // Mismo plazo que muestra el perfil: medianoche del vencimiento más tres días.
    private LocalDateTime deadline(LocalDate dueDate) {
        return dueDate
            .plusDays(3)
            .atStartOfDay();
    }

    private Notification plan(NotificationType type, LocalDateTime date) {
        return Notification
            .builder()
            .type(type)
            .amount(SubscriptionService.PRICE)
            .eventDate(date)
            .build();
    }
}
