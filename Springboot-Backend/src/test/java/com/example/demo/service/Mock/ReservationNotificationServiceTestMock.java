package com.example.demo.service.Mock;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.demo.dto.response.ReservationDTO;
import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.entities.Administrator;
import com.example.demo.entities.Client;
import com.example.demo.entities.Notification;
import com.example.demo.entities.Operator;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.entities.enums.NotificationType;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.service.NotificationService;
import com.example.demo.service.ReservationBillingService;
import com.example.demo.service.ReservationNotificationService;
import com.example.demo.service.RoomNotificationService;
import com.example.demo.service.TimeService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Prueba las reglas que eligen cada notificación a partir del detalle antes y después de una
 * operación. No carga Spring ni guarda avisos: NotificationService es simulado y ArgumentCaptor
 * recupera el borrador que recibió para revisar su tipo y sus datos.
 */
@ExtendWith(MockitoExtension.class)
public class ReservationNotificationServiceTestMock {

    @Mock
    private NotificationService notifications;

    @Mock
    private RoomNotificationService rooms;

    @Mock
    private ReservationRepository reservations;

    @Mock
    private ReservationBillingService billing;

    // Spy usa el reloj real: la llegada de mañana se calcula con la misma fecha que consulta el servicio.
    @Spy
    private TimeService time = new TimeService(event -> { });

    @InjectMocks
    private ReservationNotificationService service;

    private static final Integer ANA_ID = 10;
    private static final BigDecimal TOTAL = new BigDecimal("500000.00");
    private Client ana;
    private Reservation reservation;

    @BeforeEach
    public void setUp() {
        ana = Client
            .builder()
                .clientId(ANA_ID)
                .name("Ana")
                .lastName("Gómez")
                .build();
        Room room = Room
            .builder()
                .roomId(1)
                .number(101)
                .roomType(RoomType
                    .builder()
                        .roomTypeId(50)
                        .name("Standard")
                        .build())
                .build();
        // Llega mañana: está dentro de la ventana que prepara recepción.
        reservation = Reservation
            .builder()
                .reservationId(1)
                .reservationCode("TEST-001")
                .client(ana)
                .room(room)
                .checkInDate(time
                    .getCurrentDate()
                    .plusDays(1))
                .checkOutDate(time
                    .getCurrentDate()
                    .plusDays(3))
                .guestCount(2)
                .status(ReservationStatus.PENDING)
                .createdAt(LocalDateTime.of(2026, 5, 1, 10, 0))
                .build();
    }

    // ---------- Pagos ----------

    @Test
    public void ReservationNotificationService_paymentRegistered_PaymentCompletingPendingNotifiesConfirmation() {
        // arrange
        ReservationDetailDTO before = detail(ReservationStatus.PENDING, "200000", "0", "300000", List.of(), List.of());
        ReservationDetailDTO after = detail(ReservationStatus.CONFIRMED, "500000", "0", "0", List.of(), List.of());

        // act
        service.paymentRegistered(reservation, before, after, null);

        // assert
        // Un solo aviso: la confirmación reemplaza al de pago recibido.
        Notification notice = clientNotice();
        Assertions
            .assertThat(notice.getType())
            .isEqualTo(NotificationType.RESERVATION_CONFIRMED);
        Assertions
            .assertThat(notice.getAmount())
            .isEqualByComparingTo("300000");
    }

    @Test
    public void ReservationNotificationService_paymentRegistered_PartialPaymentNotifiesPaymentAndBalance() {
        // arrange
        ReservationDetailDTO before = detail(ReservationStatus.PENDING, "0", "0", "500000", List.of(), List.of());
        ReservationDetailDTO after = detail(ReservationStatus.PENDING, "200000", "0", "300000", List.of(), List.of());

        // act
        service.paymentRegistered(reservation, before, after, null);

        // assert
        Notification notice = clientNotice();
        Assertions
            .assertThat(notice.getType())
            .isEqualTo(NotificationType.PAYMENT_RECEIVED);
        Assertions
            .assertThat(notice.getAmount())
            .isEqualByComparingTo("200000");
        Assertions
            .assertThat(notice.getBalance())
            .isEqualByComparingTo("300000");
        // Un pago con tarjeta del cliente no avisa a ningún administrador.
        verify(notifications, never()).notifyAdmin(any(), any());
    }

    @Test
    public void ReservationNotificationService_paymentRegistered_CashPaymentAlsoNotifiesAdminInCharge() {
        // arrange
        Administrator admin = Administrator
            .builder()
                .adminId(7)
                .name("Admin")
                .build();
        Operator cashier = Operator
            .builder()
                .operatorId(5)
                .name("Olga")
                .lastName("Ruiz")
                .admin(admin)
                .build();
        ReservationDetailDTO before = detail(ReservationStatus.PENDING, "0", "0", "500000", List.of(), List.of());
        ReservationDetailDTO after = detail(ReservationStatus.PENDING, "100000", "0", "400000", List.of(), List.of());

        // act
        service.paymentRegistered(reservation, before, after, cashier);

        // assert
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).notifyAdmin(eq(admin), captor.capture());
        Assertions
            .assertThat(captor
                .getValue()
                .getType())
            .isEqualTo(NotificationType.CASH_PAYMENT_RECORDED);
        Assertions
            .assertThat(captor
                .getValue()
                .getPersonName())
            .isEqualTo("Olga Ruiz");
        Assertions
            .assertThat(captor
                .getValue()
                .getOperatorId())
            .isEqualTo(5);
    }

    // ---------- Cancelaciones y reembolsos ----------

    @Test
    public void ReservationNotificationService_cancelled_ByHotelWithCashRefundNotifiesEveryone() {
        // arrange
        // Se devolvieron 200.000 en efectivo y 300.000 con tarjeta.
        ReservationDetailDTO before = detail(ReservationStatus.CONFIRMED, "500000", "0", "0", List.of(), List.of());
        ReservationDetailDTO after = detail(ReservationStatus.CANCELLED, "0", "500000", "0",
                List.of(refund("200000", "CASH"), refund("300000", "CARD")), List.of());

        // act
        service.cancelled(reservation, before, after, true);

        // assert
        ArgumentCaptor<Notification> client = ArgumentCaptor.forClass(Notification.class);
        verify(notifications, times(2)).notifyClient(eq(ana), client.capture());
        Assertions
            .assertThat(client.getAllValues())
            .extracting(Notification::getType)
            .containsExactly(NotificationType.RESERVATION_CANCELLED_BY_HOTEL, NotificationType.REFUND_ISSUED);
        Assertions
            .assertThat(client
                .getAllValues()
                .get(1)
                .getAmount())
            .isEqualByComparingTo("500000");
        ArgumentCaptor<Notification> reception = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).notifyRole(eq(NotificationAudience.OPERATOR), reception.capture());
        // Recepción solo entrega en mano la parte en efectivo.
        Assertions
            .assertThat(reception
                .getValue()
                .getType())
            .isEqualTo(NotificationType.CASH_REFUND_TO_DELIVER);
        Assertions
            .assertThat(reception
                .getValue()
                .getAmount())
            .isEqualByComparingTo("200000");
        verify(notifications).notifyRole(eq(NotificationAudience.ADMIN), any(Notification.class));
    }

    @Test
    public void ReservationNotificationService_cancelled_ByClientArrivingTomorrowNotifiesReception() {
        // arrange
        ReservationDetailDTO before = detail(ReservationStatus.PENDING, "0", "0", "500000", List.of(), List.of());
        ReservationDetailDTO after = detail(ReservationStatus.CANCELLED, "0", "0", "0", List.of(), List.of());

        // act
        service.cancelled(reservation, before, after, false);

        // assert
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).notifyRole(eq(NotificationAudience.OPERATOR), captor.capture());
        Assertions
            .assertThat(captor
                .getValue()
                .getType())
            .isEqualTo(NotificationType.ARRIVAL_CANCELLED);
        // El cliente canceló y no hubo devolución: no recibe un aviso de su propia acción.
        verify(notifications, never()).notifyClient(any(), any());
    }

    // ---------- Ediciones ----------

    @Test
    public void ReservationNotificationService_hotelChanged_SavingWithoutChangesSendsNothing() {
        // arrange
        ReservationDetailDTO before = detail(ReservationStatus.CONFIRMED, "500000", "0", "0", List.of(), List.of());
        ReservationDetailDTO after = detail(ReservationStatus.CONFIRMED, "500000", "0", "0", List.of(), List.of());

        // act
        service.hotelChanged(reservation, before, after);

        // assert
        verifyNoInteractions(notifications);
    }

    @Test
    public void ReservationNotificationService_clientChanged_ServicesAddedDuringStayNotifyReception() {
        // arrange
        ReservationDetailDTO before = detail(ReservationStatus.CHECKED_IN, "500000", "0", "0", List.of(), List.of());
        ReservationDetailDTO after = detail(ReservationStatus.CHECKED_IN, "500000", "0", "45000", List.of(),
                List.of(new ReservationDetailDTO.ChargeDTO(1, 30, "Room Service", 1,
                        new BigDecimal("45000"), new BigDecimal("45000"), null)));

        // act
        service.clientChanged(reservation, before, after);

        // assert
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).notifyRole(eq(NotificationAudience.OPERATOR), captor.capture());
        Assertions
            .assertThat(captor
                .getValue()
                .getType())
            .isEqualTo(NotificationType.IN_HOUSE_SERVICES_ADDED);
        Assertions
            .assertThat(captor
                .getValue()
                .getDetail())
            .isEqualTo("Room Service");
        Assertions
            .assertThat(captor
                .getValue()
                .getRoomNumber())
            .isEqualTo(101);
    }

    /** Recupera el único aviso que recibió el cliente en la prueba. */
    private Notification clientNotice() {
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).notifyClient(eq(ana), captor.capture());
        return captor.getValue();
    }

    private ReservationDetailDTO.RefundViewDTO refund(String amount, String method) {
        return new ReservationDetailDTO.RefundViewDTO(null, new BigDecimal(amount), method, "CANCELLATION",
                "APPROVED", "", LocalDateTime.of(2026, 5, 2, 10, 0), "Client self-service");
    }

    /** Detalle financiero simulado con el estado de la reserva antes o después de la operación. */
    private ReservationDetailDTO detail(ReservationStatus status, String paid, String refunded, String balance,
            List<ReservationDetailDTO.RefundViewDTO> refunds, List<ReservationDetailDTO.ChargeDTO> charges) {
        ReservationDTO summary = ReservationDTO.fromReservation(reservation);
        summary.setStatus(status);
        return new ReservationDetailDTO(
            summary,
            ANA_ID,
            1,
            2,
            reservation.getCreatedAt(),
            new BigDecimal("250000"),
            2L,
            200,
            "PENDING",
            reservation.getCreatedAt(),
            TOTAL,
            TOTAL,
            new BigDecimal(paid),
            new BigDecimal(refunded),
            new BigDecimal(balance),
            charges,
            List.of(),
            refunds,
            null,
            false,
            null
        );
    }
}
