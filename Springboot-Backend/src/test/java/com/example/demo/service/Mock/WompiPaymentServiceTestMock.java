package com.example.demo.service.Mock;

import com.example.demo.dto.response.BookingQuoteDTO;
import com.example.demo.dto.response.QuoteRoomTypeDTO;
import com.example.demo.entities.WompiPayment;
import com.example.demo.entities.WompiPayment.Kind;
import com.example.demo.entities.WompiPayment.Status;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.RefundRepository;
import com.example.demo.repository.WompiPaymentRepository;
import com.example.demo.service.BookingPaymentValidator;
import com.example.demo.service.BookingService;
import com.example.demo.service.ReservationNotificationService;
import com.example.demo.service.ReservationServiceImpl;
import com.example.demo.service.SubscriptionService;
import com.example.demo.service.WompiGateway;
import com.example.demo.service.WompiGateway.RefundResult;
import com.example.demo.service.WompiGateway.Transaction;
import com.example.demo.service.WompiPaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * U07. Qué hace el hotel con el resultado que informa Wompi. El servicio es real; la pasarela, los
 * intentos guardados y los servicios de reservas y planes son simulados. El gestor de transacciones
 * simulado deja correr cada bloque transaccional sin base de datos.
 */
@ExtendWith(MockitoExtension.class)
public class WompiPaymentServiceTestMock {

    private static final String REFERENCE = "ATL-attempt-1";
    private static final String TRANSACTION_ID = "15113-1781000000-1";
    private static final long AMOUNT_IN_CENTS = 15_000_000L;

    @Mock
    private WompiPaymentRepository payments;

    @Mock
    private ClientRepository clients;

    @Mock
    private RefundRepository refunds;

    @Mock
    private BookingService booking;

    @Mock
    private ReservationServiceImpl reservations;

    @Mock
    private ReservationNotificationService reservationNotifications;

    @Mock
    private SubscriptionService subscriptions;

    @Mock
    private BookingPaymentValidator validator;

    @Mock
    private WompiGateway gateway;

    @Mock
    private PlatformTransactionManager transactionManager;

    private final JsonMapper json = JsonMapper
        .builder()
        .build();
    private WompiPaymentService service;

    @BeforeEach
    public void setUp() {
        service = new WompiPaymentService(payments, clients, refunds, booking, reservations, reservationNotifications,
                subscriptions, validator, gateway, json, transactionManager);
    }

    @Test
    public void WompiPaymentService_receiveEvent_RepeatedApprovalIsAppliedOnce() {
        // arrange
        // Wompi reintenta el mismo aviso: el abono del saldo solo debe registrarse la primera vez.
        WompiPayment attempt = attempt(Kind.RESERVATION_BALANCE);
        attempt.setReservationId(50);
        Mockito
            .when(gateway.readTransaction(TRANSACTION_ID))
            .thenReturn(approved(AMOUNT_IN_CENTS, "COP"));
        Mockito
            .when(reservations.applyWompiBalance(50, 10, new BigDecimal("150000.00"), TRANSACTION_ID))
            .thenReturn(true);

        // act
        service.receiveEvent(event("transaction.updated"));
        service.receiveEvent(event("transaction.updated"));

        // assert
        Assertions
            .assertThat(attempt.getStatus())
            .isEqualTo(Status.APPROVED);
        Assertions
            .assertThat(attempt.getTransactionId())
            .isEqualTo(TRANSACTION_ID);
        Mockito
            .verify(reservations, Mockito.times(1))
            .applyWompiBalance(50, 10, new BigDecimal("150000.00"), TRANSACTION_ID);
    }

    @ParameterizedTest(name = "cobro de {0} {1} no coincide con el intento")
    @CsvSource({
        "100, COP",
        "15000000, USD"
    })
    public void WompiPaymentService_receiveEvent_DifferentAmountOrCurrencyIsRejected(long cents, String currency) {
        // arrange
        WompiPayment attempt = attempt(Kind.RESERVATION_BALANCE);
        Mockito
            .when(gateway.readTransaction(TRANSACTION_ID))
            .thenReturn(approved(cents, currency));

        // act + assert
        // Un cobro distinto al firmado no confirma nada: el intento sigue abierto y no se abona.
        Assertions
            .assertThatThrownBy(() -> service.receiveEvent(event("transaction.updated")))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(error -> Assertions
                .assertThat(((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST));
        Assertions
            .assertThat(attempt.getStatus())
            .isEqualTo(Status.OPEN);
        Mockito
            .verifyNoInteractions(reservations, booking, subscriptions);
    }

    @Test
    public void WompiPaymentService_receiveEvent_ApprovedBookingWithoutRoomIsMarkedForRefund() {
        // arrange
        // El cliente pagó, pero la habitación ya no está disponible: el hotel no puede quedarse el dinero.
        WompiPayment attempt = attempt(Kind.BOOKING);
        attempt.setRoomId(301);
        attempt.setBookingQuote(json.writeValueAsString(quote()));
        Mockito
            .when(gateway.readTransaction(TRANSACTION_ID))
            .thenReturn(approved(AMOUNT_IN_CENTS, "COP"));
        Mockito
            .when(booking.confirmPaidBooking(ArgumentMatchers.eq(10), ArgumentMatchers.eq(301), ArgumentMatchers.any(),
                    ArgumentMatchers.eq(new BigDecimal("150000.00")), ArgumentMatchers.eq(TRANSACTION_ID)))
            .thenReturn(null);

        // act
        service.receiveEvent(event("transaction.updated"));

        // assert
        Assertions
            .assertThat(attempt.getStatus())
            .isEqualTo(Status.REFUND_REQUIRED);
        Assertions
            .assertThat(attempt.getReservationId())
            .isNull();
    }

    @Test
    public void WompiPaymentService_receiveEvent_DeclinedRenewalLeavesThePlanDelayed() {
        // arrange
        WompiPayment attempt = attempt(Kind.RENEW);
        Mockito
            .when(gateway.readTransaction(TRANSACTION_ID))
            .thenReturn(new Transaction(TRANSACTION_ID, REFERENCE, "DECLINED", AMOUNT_IN_CENTS, "COP"));

        // act
        service.receiveEvent(event("transaction.updated"));

        // assert
        // El rechazo llega al plan para dejarlo atrasado y avisar al cliente; el intento queda cerrado.
        Mockito
            .verify(subscriptions)
            .applyWompiSubscription(attempt, false);
        Assertions
            .assertThat(attempt.getStatus())
            .isEqualTo(Status.DECLINED);
    }

    @Test
    public void WompiPaymentService_receiveEvent_OtherEventTypesAreIgnored() {
        // act
        service.receiveEvent(event("nequi_token.updated"));

        // assert
        // El aviso está firmado, pero no informa un cobro: no se consulta ni se modifica nada.
        Mockito
            .verify(gateway)
            .validateEvent(ArgumentMatchers.any());
        Mockito
            .verifyNoMoreInteractions(gateway);
        Mockito
            .verifyNoInteractions(payments);
    }

    @Test
    public void WompiPaymentService_processWompiPayments_RequiredRefundIsSubmittedOnceAndClosed() {
        // arrange
        WompiPayment attempt = attempt(Kind.BOOKING);
        attempt.setStatus(Status.REFUND_REQUIRED);
        attempt.setTransactionId(TRANSACTION_ID);
        Mockito
            .when(payments.findReferencesToProcess(ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any()))
            .thenReturn(List.of(REFERENCE));
        Mockito
            .when(gateway.refund(TRANSACTION_ID, AMOUNT_IN_CENTS, "ATL-refund-" + REFERENCE))
            .thenReturn(new RefundResult("refund-1", "APPROVED"));

        // act
        service.processWompiPayments();

        // assert
        // Se devuelve el importe completo del cobro y el intento queda cerrado con el identificador de Wompi.
        Assertions
            .assertThat(attempt.getStatus())
            .isEqualTo(Status.REFUNDED);
        Assertions
            .assertThat(attempt.getRefundId())
            .isEqualTo("refund-1");
        Mockito
            .verify(gateway, Mockito.times(1))
            .refund(TRANSACTION_ID, AMOUNT_IN_CENTS, "ATL-refund-" + REFERENCE);
    }

    @Test
    public void WompiPaymentService_processWompiPayments_UncertainRefundIsNotSentTwice() {
        // arrange
        // Una respuesta perdida dejó el reembolso enviado sin confirmar: repetir el POST podría devolver dos veces.
        WompiPayment attempt = attempt(Kind.BOOKING);
        attempt.setStatus(Status.REFUND_SUBMITTED);
        attempt.setTransactionId(TRANSACTION_ID);
        Mockito
            .when(payments.findReferencesToProcess(ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any()))
            .thenReturn(List.of(REFERENCE));

        // act
        service.processWompiPayments();

        // assert
        Assertions
            .assertThat(attempt.getStatus())
            .isEqualTo(Status.REFUND_REVIEW);
        Mockito
            .verify(gateway, Mockito.never())
            .refund(ArgumentMatchers.any(), ArgumentMatchers.anyLong(), ArgumentMatchers.any());
    }

    // ---------- Utilidades ----------

    /** Intento abierto del cliente 10 por COP 150.000, guardado bajo su referencia. */
    private WompiPayment attempt(Kind kind) {
        WompiPayment attempt = WompiPayment
            .builder()
                .reference(REFERENCE)
                .kind(kind)
                .status(Status.OPEN)
                .clientId(10)
                .amountInCents(AMOUNT_IN_CENTS)
                .nextCheckAt(Instant.now().minusSeconds(1))
                .build();
        Mockito
            .lenient()
            .when(payments.lockByReference(REFERENCE))
            .thenReturn(Optional.of(attempt));
        return attempt;
    }

    private static Transaction approved(long cents, String currency) {
        return new Transaction(TRANSACTION_ID, REFERENCE, "APPROVED", cents, currency);
    }

    private ObjectNode event(String type) {
        ObjectNode event = json.createObjectNode();
        event.put("event", type);
        event
            .putObject("data")
            .putObject("transaction")
            .put("id", TRANSACTION_ID);
        return event;
    }

    private static BookingQuoteDTO quote() {
        LocalDate checkIn = LocalDate.of(2026, 7, 1);
        return new BookingQuoteDTO(new QuoteRoomTypeDTO("Deluxe", new BigDecimal("250000.00"), null), checkIn,
                checkIn.plusDays(2), 2, 2, new BigDecimal("500000.00"), List.of(), new BigDecimal("500000.00"),
                new BigDecimal("500000.00"), false);
    }
}
