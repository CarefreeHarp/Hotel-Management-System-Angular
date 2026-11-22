package com.example.demo.service;

import com.example.demo.entities.Notification;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.entities.enums.NotificationType;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.ReservationRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Avisos de habitaciones para recepción (O1, O2), limpieza (W1, W2) y mantenimiento (W3, W4).
 * Solo considera habitaciones activas: son las que muestran el tablero y el portal de trabajadores.
 */
@Service
@Transactional
public class RoomNotificationService {
    private final NotificationService notifications;
    private final ReservationRepository reservations;
    private final TimeService time;

    public RoomNotificationService(NotificationService notifications, ReservationRepository reservations,
            TimeService time) {
        this.notifications = notifications;
        this.reservations = reservations;
        this.time = time;
    }

    /** W1 a los janitors, o W2 si alguien llega hoy a esa habitación. */
    public void needsCleaning(Room room) {
        if (!active(room)) {
            return;
        }
        Reservation arrival = arrivalToday(room, time.getCurrentDate());
        notifications.notifyRole(
            NotificationAudience.JANITOR,
            about(room, arrival, arrival == null ? NotificationType.ROOM_TO_CLEAN : NotificationType.URGENT_CLEANING)
        );
    }

    /** W3 a los laborers, o W4 si hay un huésped dentro o una llegada hoy. Con llegada también avisa a recepción (O2). */
    public void needsMaintenance(Room room) {
        if (!active(room)) {
            return;
        }
        Reservation arrival = arrivalToday(room, time.getCurrentDate());
        boolean guestInside = reservations.existsByRoom_RoomIdAndStatus(room.getRoomId(), ReservationStatus.CHECKED_IN);
        notifications.notifyRole(
            NotificationAudience.LABORER,
            about(room, arrival, arrival != null || guestInside ? NotificationType.URGENT_MAINTENANCE : NotificationType.ROOM_TO_REPAIR)
        );
        if (arrival != null) {
            notifications.notifyRole(NotificationAudience.OPERATOR, about(room, arrival, NotificationType.ARRIVAL_ROOM_IN_MAINTENANCE));
        }
    }

    /** O1: la habitación quedó disponible y su huésped llega hoy, así recepción puede hacer el check-in. */
    public void ready(Room room) {
        if (!active(room) || room.getStatus() != RoomStatus.AVAILABLE) {
            return;
        }
        Reservation arrival = arrivalToday(room, time.getCurrentDate());
        if (arrival != null) {
            notifications.notifyRole(NotificationAudience.OPERATOR, about(room, arrival, NotificationType.ROOM_READY_FOR_ARRIVAL));
        }
    }

    /** W2: una reserva nueva que llega hoy quedó en una habitación que todavía se está limpiando. */
    public void arrivalAssigned(Reservation reservation) {
        Room room = reservation.getRoom();
        if (active(room) && room.getStatus() == RoomStatus.CLEANING && reservation
            .getCheckInDate()
            .equals(time.getCurrentDate())) {
            notifications.notifyRole(NotificationAudience.JANITOR, about(room, reservation, NotificationType.URGENT_CLEANING));
        }
    }

    /** Medianoche: llegadas del día cuya habitación aún no está lista (W2, o W4 y O2). */
    public void dailyAlerts(LocalDate day) {
        for (Reservation arrival : reservations.findByStatusInAndCheckInDate(
            List.of(ReservationStatus.PENDING, ReservationStatus.CONFIRMED),
            day
        )) {
            Room room = arrival.getRoom();
            if (!active(room)) {
                continue;
            }
            if (room.getStatus() == RoomStatus.CLEANING) {
                notifications.notifyRole(NotificationAudience.JANITOR, about(room, arrival, NotificationType.URGENT_CLEANING));
            } else if (room.getStatus() == RoomStatus.MAINTENANCE) {
                notifications.notifyRole(NotificationAudience.LABORER, about(room, arrival, NotificationType.URGENT_MAINTENANCE));
                notifications.notifyRole(NotificationAudience.OPERATOR, about(room, arrival, NotificationType.ARRIVAL_ROOM_IN_MAINTENANCE));
            }
        }
    }

    private boolean active(Room room) {
        return room != null && room.getActivationStatus() == ActivationStatus.ACTIVE;
    }

    // Usa la misma lista de llegadas del tablero: pendientes o confirmadas cuya estancia incluye el día.
    private Reservation arrivalToday(Room room, LocalDate day) {
        for (Reservation arrival : reservations.findArrivals(day)) {
            if (arrival.getRoom() != null && arrival
                .getRoom()
                .getRoomId()
                .equals(room.getRoomId())) {
                return arrival;
            }
        }
        return null;
    }

    private Notification about(Room room, Reservation arrival, NotificationType type) {
        Notification.NotificationBuilder draft = Notification
            .builder()
            .type(type)
            .roomNumber(room.getNumber());
        if (arrival != null) {
            draft
                .reservationId(arrival.getReservationId())
                .reservationCode(arrival.getReservationCode())
                .personName(NotificationService.guestName(arrival))
                .eventDate(arrival
                    .getCheckInDate()
                    .atStartOfDay());
        }
        return draft.build();
    }
}
