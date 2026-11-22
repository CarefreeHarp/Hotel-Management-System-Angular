package com.example.demo.service;

import com.example.demo.dto.response.ReservationDTO;
import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.entities.Notification;
import com.example.demo.entities.Operator;
import com.example.demo.entities.Refund;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.entities.enums.NotificationType;
import com.example.demo.entities.enums.RefundReason;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.ReservationRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Decide los avisos de reservas, pagos y reembolsos comparando el detalle antes y después de
 * cada operación. Regla general: una notificación por hecho y destinatario. Un pago que completa
 * una reserva pendiente avisa la confirmación (C2) en lugar del pago (C3).
 */
@Service
@Transactional
public class ReservationNotificationService {
    private static final int DETAIL_LENGTH = 500;
    private final NotificationService notifications;
    private final RoomNotificationService rooms;
    private final TimeService time;
    private final ReservationRepository reservations;
    private final ReservationBillingService billing;

    public ReservationNotificationService(NotificationService notifications, RoomNotificationService rooms,
            TimeService time, ReservationRepository reservations, ReservationBillingService billing) {
        this.notifications = notifications;
        this.rooms = rooms;
        this.time = time;
        this.reservations = reservations;
        this.billing = billing;
    }

    /** C1 o C2 al cliente, O4 si llega hoy o mañana y W2 si su habitación aún se limpia. */
    public void reservationCreated(Reservation reservation, ReservationDetailDTO detail) {
        NotificationType type = reservation.getStatus() == ReservationStatus.CONFIRMED
                ? NotificationType.RESERVATION_CONFIRMED : NotificationType.RESERVATION_PENDING;
        notifications.notifyClient(reservation.getClient(), about(reservation, type)
            .balance(detail.balance())
            .build());
        if (arrivesSoon(reservation.getStatus(), reservation)) {
            notifications.notifyRole(NotificationAudience.OPERATOR, about(reservation, NotificationType.NEW_ARRIVAL_BOOKED).build());
        }
        rooms.arrivalAssigned(reservation);
    }

    /** C2 o C3 al cliente. Un cobro en efectivo también avisa al administrador a cargo del operario (A4). */
    public void paymentRegistered(Reservation reservation, ReservationDetailDTO before, ReservationDetailDTO after,
            Operator cashier) {
        BigDecimal amount = after
            .paidTotal()
            .subtract(before.paidTotal());
        if (amount.signum() <= 0) {
            return;
        }
        boolean confirmed = status(before) == ReservationStatus.PENDING && status(after) == ReservationStatus.CONFIRMED;
        notifications.notifyClient(reservation.getClient(), about(
            reservation,
            confirmed ? NotificationType.RESERVATION_CONFIRMED : NotificationType.PAYMENT_RECEIVED
        )
            .amount(amount)
            .balance(after.balance())
            .build());
        if (cashier != null) {
            notifications.notifyAdmin(cashier.getAdmin(), about(reservation, NotificationType.CASH_PAYMENT_RECORDED)
                .amount(amount)
                .operatorId(cashier.getOperatorId())
                .personName(cashier.getName() + " " + cashier.getLastName())
                .build());
        }
    }

    /** Edición del propio cliente: cambio de estado de pago, reembolso y servicios pedidos durante la estancia (O7). */
    public void clientChanged(Reservation reservation, ReservationDetailDTO before, ReservationDetailDTO after) {
        paymentStatusChanged(reservation, before, after);
        refunds(reservation, before, after);
        List<String> added = addedServices(before, after);
        if (status(after) == ReservationStatus.CHECKED_IN && !added.isEmpty()) {
            notifications.notifyRole(NotificationAudience.OPERATOR, about(reservation, NotificationType.IN_HOUSE_SERVICES_ADDED)
                .detail(limit(String.join(", ", added)))
                .build());
        }
    }

    /** Edición del personal: C9 si la cancela; si cambió algo, C6 y el cambio de estado de pago. Siempre los reembolsos. */
    public void hotelChanged(Reservation reservation, ReservationDetailDTO before, ReservationDetailDTO after) {
        if (status(after) == ReservationStatus.CANCELLED && status(before) != ReservationStatus.CANCELLED) {
            notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.RESERVATION_CANCELLED_BY_HOTEL).build());
        } else if (changed(before, after)) {
            notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.RESERVATION_CHANGED_BY_HOTEL)
                .amount(after.total())
                .build());
            paymentStatusChanged(reservation, before, after);
        }
        refunds(reservation, before, after);
    }

    /** Cancelación: C9 si la hizo el hotel; O5 si el cliente canceló una llegada de hoy o mañana. Siempre los reembolsos. */
    public void cancelled(Reservation reservation, ReservationDetailDTO before, ReservationDetailDTO after,
            boolean byHotel) {
        if (status(before) == ReservationStatus.CANCELLED) {
            return;
        }
        if (byHotel) {
            notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.RESERVATION_CANCELLED_BY_HOTEL).build());
        } else if (arrivesSoon(status(before), reservation)) {
            notifications.notifyRole(NotificationAudience.OPERATOR, about(reservation, NotificationType.ARRIVAL_CANCELLED).build());
        }
        refunds(reservation, before, after);
    }

    /** C10: se avisa antes del borrado, mientras la reserva conserva su cliente. */
    public void deleted(Reservation reservation) {
        notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.RESERVATION_DELETED_BY_HOTEL).build());
    }

    /** C11 con el número de la habitación asignada. */
    public void checkedIn(Reservation reservation) {
        notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.CHECK_IN_COMPLETED).build());
    }

    /** C13 al cliente y W1 o W2 si la habitación quedó en limpieza. Una habitación en mantenimiento conserva su estado. */
    public void checkedOut(Reservation reservation) {
        notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.CHECK_OUT_COMPLETED).build());
        if (reservation.getRoom() != null && reservation
            .getRoom()
            .getStatus() == RoomStatus.CLEANING) {
            rooms.needsCleaning(reservation.getRoom());
        }
    }

    /** C14 a cada cliente cuya reserva cerró la medianoche sin check-in. */
    public void noShows(List<Reservation> closed) {
        for (Reservation reservation : closed) {
            notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.RESERVATION_NO_SHOW)
                .eventDate(reservation
                    .getCheckOutDate()
                    .atStartOfDay())
                .build());
        }
    }

    /** Medianoche: C4 a 3 días y 1 día de la llegada, C5 la víspera, C12 el día de salida y O10 las llegadas del día sin pagar. */
    public void dailyReminders(LocalDate day) {
        for (LocalDate arrival : List.of(day.plusDays(3), day.plusDays(1))) {
            for (Reservation reservation : reservations.findByStatusAndCheckInDate(ReservationStatus.PENDING, arrival)) {
                notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.PAYMENT_REMINDER)
                    .balance(balance(reservation))
                    .build());
            }
        }
        for (Reservation reservation : reservations.findByStatusAndCheckInDate(ReservationStatus.CONFIRMED, day.plusDays(1))) {
            notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.ARRIVAL_REMINDER).build());
        }
        for (Reservation reservation : reservations.findByStatusAndCheckOutDate(ReservationStatus.CHECKED_IN, day)) {
            notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.DEPARTURE_TODAY)
                .balance(balance(reservation))
                .build());
        }
        for (Reservation reservation : reservations.findByStatusAndCheckInDate(ReservationStatus.PENDING, day)) {
            notifications.notifyRole(NotificationAudience.OPERATOR, about(reservation, NotificationType.ARRIVAL_PENDING_PAYMENT)
                .balance(balance(reservation))
                .build());
        }
    }

    // C2 cuando el saldo queda cubierto y C7 cuando una reserva pagada vuelve a tener saldo pendiente.
    private void paymentStatusChanged(Reservation reservation, ReservationDetailDTO before, ReservationDetailDTO after) {
        if (status(before) == ReservationStatus.PENDING && status(after) == ReservationStatus.CONFIRMED) {
            notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.RESERVATION_CONFIRMED)
                .balance(after.balance())
                .build());
        } else if (status(before) == ReservationStatus.CONFIRMED && status(after) == ReservationStatus.PENDING) {
            notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.NEW_BALANCE_DUE)
                .balance(after.balance())
                .build());
        }
    }

    /**
     * C8 al cliente y A5 a administración por lo devuelto en la operación. Si una parte fue en
     * efectivo, recepción debe entregarla en mano (O3). Se compara el detalle por método: el orden
     * de dos reembolsos registrados en el mismo instante no altera el resultado.
     */
    private void refunds(Reservation reservation, ReservationDetailDTO before, ReservationDetailDTO after) {
        BigDecimal refunded = after
            .refundedTotal()
            .subtract(before.refundedTotal());
        if (refunded.signum() <= 0) {
            return;
        }
        BigDecimal cash = cashRefunded(after).subtract(cashRefunded(before));
        // Una cancelación devuelve por CANCELLATION. Cualquier otra rebaja del total devuelve por MODIFICATION.
        RefundReason reason = status(after) == ReservationStatus.CANCELLED
            ? RefundReason.CANCELLATION : RefundReason.MODIFICATION;
        notifyRefundIssued(
            reservation,
            refunded,
            cash,
            reason
        );
    }

    /** Avisa cuando Wompi confirma la devolución. El saldo en efectivo se notificó al registrarse. */
    public void wompiRefundApproved(Refund refund) {
        Reservation reservation = refund
            .getFolio()
            .getReservation();
        if (reservation != null) {
            notifyRefundIssued(
                reservation,
                refund.getAmount(),
                BigDecimal.ZERO,
                refund.getReason()
            );
        }
    }

    private void notifyRefundIssued(
        Reservation reservation,
        BigDecimal refunded,
        BigDecimal cash,
        RefundReason reason
    ) {
        notifications.notifyClient(reservation.getClient(), about(reservation, NotificationType.REFUND_ISSUED)
            .amount(refunded)
            .detail(reason.name())
            .build());
        if (cash.signum() > 0) {
            notifications.notifyRole(NotificationAudience.OPERATOR, about(reservation, NotificationType.CASH_REFUND_TO_DELIVER)
                .amount(cash)
                .build());
        }
        notifications.notifyRole(NotificationAudience.ADMIN, about(reservation, NotificationType.REFUND_RECORDED)
            .amount(refunded)
            .detail(reason.name())
            .build());
    }

    private BigDecimal cashRefunded(ReservationDetailDTO detail) {
        BigDecimal total = BigDecimal.ZERO;
        for (ReservationDetailDTO.RefundViewDTO refund : detail.refunds()) {
            if ("CASH".equals(refund.refundMethod()) && "APPROVED".equals(refund.status())) {
                total = total.add(refund.amount());
            }
        }
        return total;
    }

    // Servicios nuevos de la estancia: cargos con un servicio que no existía antes de la edición.
    private List<String> addedServices(ReservationDetailDTO before, ReservationDetailDTO after) {
        Set<Integer> previous = serviceIds(before);
        List<String> added = new ArrayList<>();
        for (ReservationDetailDTO.ChargeDTO charge : after.charges()) {
            if (charge.serviceId() != null && !previous.contains(charge.serviceId())) {
                added.add(charge.concept());
            }
        }
        return added;
    }

    private Set<Integer> serviceIds(ReservationDetailDTO detail) {
        Set<Integer> ids = new HashSet<>();
        for (ReservationDetailDTO.ChargeDTO charge : detail.charges()) {
            if (charge.serviceId() != null) {
                ids.add(charge.serviceId());
            }
        }
        return ids;
    }

    // Guardar el formulario sin cambios no debe avisar al cliente de una modificación inexistente.
    private boolean changed(ReservationDetailDTO before, ReservationDetailDTO after) {
        ReservationDTO previous = before.reservation();
        ReservationDTO current = after.reservation();
        return !Objects.equals(previous.getCheckInDate(), current.getCheckInDate())
                || !Objects.equals(previous.getCheckOutDate(), current.getCheckOutDate())
                || !Objects.equals(previous.getGuestCount(), current.getGuestCount())
                || previous.getStatus() != current.getStatus()
                || !Objects.equals(previous.getRoomNumber(), current.getRoomNumber())
                || before
                    .total()
                    .compareTo(after.total()) != 0
                || !serviceIds(before).equals(serviceIds(after));
    }

    // Llega hoy (o llegó tarde) o mañana y aún no hizo check-in: es la ventana que prepara recepción.
    private boolean arrivesSoon(ReservationStatus status, Reservation reservation) {
        LocalDate today = time.getCurrentDate();
        return (status == ReservationStatus.PENDING || status == ReservationStatus.CONFIRMED)
                && !reservation
                    .getCheckInDate()
                    .isAfter(today.plusDays(1))
                && reservation
                    .getCheckOutDate()
                    .isAfter(today);
    }

    private BigDecimal balance(Reservation reservation) {
        return billing
            .detail(reservation)
            .balance();
    }

    private ReservationStatus status(ReservationDetailDTO detail) {
        return detail
            .reservation()
            .getStatus();
    }

    private String limit(String text) {
        return text.length() <= DETAIL_LENGTH ? text : text.substring(0, DETAIL_LENGTH);
    }

    // Datos comunes de la reserva. Cada aviso agrega después su importe, saldo o detalle.
    private Notification.NotificationBuilder about(Reservation reservation, NotificationType type) {
        return Notification
            .builder()
            .type(type)
            .reservationId(reservation.getReservationId())
            .reservationCode(reservation.getReservationCode())
            .roomNumber(reservation.getRoom() == null ? null : reservation
                .getRoom()
                .getNumber())
            .personName(NotificationService.guestName(reservation))
            .eventDate(reservation
                .getCheckInDate()
                .atStartOfDay());
    }
}
