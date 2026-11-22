package com.example.demo.service;

import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recordatorios de un día del reloj. Todos se guardan en una sola transacción y el coordinador la
 * ejecuta como último paso del día: si algo falla, el día se repite completo sin duplicar avisos.
 */
@Service
@Transactional
public class DailyNotificationService {
    private final ReservationNotificationService reservations;
    private final RoomNotificationService rooms;
    private final SubscriptionNotificationService subscriptions;

    public DailyNotificationService(ReservationNotificationService reservations, RoomNotificationService rooms,
            SubscriptionNotificationService subscriptions) {
        this.reservations = reservations;
        this.rooms = rooms;
        this.subscriptions = subscriptions;
    }

    /** C4, C5, C12 y O10 de reservas; O2, W2 y W4 de habitaciones; C16 y C19 de AtlanPlus+. */
    public void remind(LocalDate day) {
        reservations.dailyReminders(day);
        rooms.dailyAlerts(day);
        subscriptions.dailyReminders(day);
    }
}
