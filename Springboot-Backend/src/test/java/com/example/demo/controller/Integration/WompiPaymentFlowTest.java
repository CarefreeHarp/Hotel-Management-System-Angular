package com.example.demo.controller.Integration;

import com.example.demo.dto.request.BookingRoomReferenceDTO;
import com.example.demo.dto.request.ClientReferenceDTO;
import com.example.demo.dto.request.RoomHoldRequestDTO;
import com.example.demo.dto.request.RoomTypeReferenceDTO;
import com.example.demo.dto.request.WompiBookingRequestDTO;
import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.dto.response.RoomHoldDTO;
import com.example.demo.dto.response.WompiCheckoutDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Operator;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.WompiPayment;
import com.example.demo.entities.WompiPayment.Status;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.service.BookingService;
import com.example.demo.service.RoleService;
import com.example.demo.service.TimeService;
import com.example.demo.service.WompiGateway;
import com.example.demo.service.WompiGateway.RefundResult;
import com.example.demo.service.WompiGateway.Transaction;
import com.example.demo.service.WompiPaymentService;
import com.example.demo.service.interfaces.ReservationService;
import com.example.demo.support.HotelFixtures;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * I08, I09 e I10. El dinero que entra por Wompi, sin red: la pasarela es real (firma el checkout y valida
 * los avisos con secretos de prueba) y solo se simulan sus llamadas a la API de Wompi. Cada flujo confirma
 * sus datos, por eso usa una base H2 propia. El procesador en segundo plano también corre cada 5 segundos:
 * los reembolsos se esperan hasta su estado final en lugar de suponer quién los procesó primero.
 */
@SpringBootTest(webEnvironment = SpringBootTest
    .WebEnvironment
    .RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:wompidb;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "app.mail.enabled=false",
        "app.wompi.public-key=pub_test_atlan",
        "app.wompi.private-key=prv_test_atlan",
        "app.wompi.event-secret=" + WompiPaymentFlowTest.EVENT_SECRET,
        "app.wompi.integrity-secret=test_integrity_secret",
        "app.wompi.environment=sandbox"
})
@ActiveProfiles("test")
@DirtiesContext
public class WompiPaymentFlowTest {

    static final String EVENT_SECRET = "test_events_secret";

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private WompiPaymentService wompi;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private TimeService timeService;

    @Autowired
    private RoleService roleService;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private EntityManager entityManager;

    // Real salvo las llamadas de red que cada prueba configura.
    @MockitoSpyBean
    private WompiGateway gateway;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper
        .builder()
        .build();

    // ---------- I08. Reserva pagada con Wompi ----------

    @Test
    public void WompiBooking_fullPaymentApproved_ConfirmsTheReservationWithItsPayment() {
        // arrange
        // Dos noches a 300.000 en la única habitación del tipo. El cliente elige la habitación y paga todo.
        Stay stay = prepareStay("Paga todo");
        String reference = startBooking(stay, "600000");
        approve(reference, "tx-full", 60_000_000L);

        // act
        wompi.verifyReturnedPayment(stay.clientId(), reference, "tx-full");

        // assert
        WompiPayment attempt = attempt(reference);
        Assertions
            .assertThat(attempt.getStatus())
            .isEqualTo(Status.APPROVED);
        ReservationDetailDTO detail = reservationService.readReservationDetails(attempt.getReservationId());
        Assertions
            .assertThat(detail
                .reservation()
                .getStatus())
            .isEqualTo(ReservationStatus.CONFIRMED);
        Assertions
            .assertThat(detail.folioStatus())
            .isEqualTo("PAID");
        Assertions
            .assertThat(detail.payments())
            .singleElement()
            .satisfies(payment -> {
                Assertions
                    .assertThat(payment.amount())
                    .isEqualByComparingTo("600000");
                Assertions
                    .assertThat(payment.paymentMethod())
                    .isEqualTo("WOMPI");
            });
        // La retención se consumió: la habitación ya es de la reserva, no de una selección temporal.
        Assertions
            .assertThat(count("SELECT COUNT(h) FROM RoomHold h WHERE h.clientId = :id", stay.clientId()))
            .isZero();
    }

    @Test
    public void WompiBooking_partialPaymentApproved_LeavesTheRestAsBalance() {
        // arrange
        Stay stay = prepareStay("Abona");
        String reference = startBooking(stay, "150000");
        approve(reference, "tx-partial", 15_000_000L);

        // act
        wompi.verifyReturnedPayment(stay.clientId(), reference, "tx-partial");

        // assert
        ReservationDetailDTO detail = reservationService.readReservationDetails(attempt(reference).getReservationId());
        Assertions
            .assertThat(detail
                .reservation()
                .getStatus())
            .isEqualTo(ReservationStatus.PENDING);
        Assertions
            .assertThat(detail.balance())
            .isEqualByComparingTo("450000");
    }

    @Test
    public void WompiBooking_approvalAfterTheRoomWasSold_IsRefundedAutomatically() {
        // arrange
        // El cliente abrió el checkout, pero tardó: su retención venció y otro cliente se llevó la habitación.
        Stay stay = prepareStay("Tarda");
        String reference = startBooking(stay, "600000");
        transactions.executeWithoutResult(status -> entityManager
            .createQuery("UPDATE RoomHold hold SET hold.expiresAt = :expired WHERE hold.clientId = :clientId")
            .setParameter("expired", Instant
                .now()
                .minusSeconds(1))
            .setParameter("clientId", stay.clientId())
            .executeUpdate());
        Integer other = transactions.execute(status -> new HotelFixtures(entityManager, roleService, null)
            .client("Rapido")
            .getClientId());
        bookingService.createReservation(request(other, stay.typeId(), stay.checkIn()));
        approve(reference, "tx-late", 60_000_000L);
        Mockito
            .doReturn(new RefundResult("refund-late", "APPROVED"))
            .when(gateway)
            .refund("tx-late", 60_000_000L, "ATL-refund-" + reference);

        // act
        wompi.verifyReturnedPayment(stay.clientId(), reference, "tx-late");
        Status afterApproval = attempt(reference).getStatus();
        WompiPayment refunded = awaitStatus(reference, Status.REFUNDED);

        // assert
        // No se crea una reserva sin habitación: el cobro se marca para reembolso y Wompi lo devuelve completo.
        Assertions
            .assertThat(afterApproval)
            .isIn(Status.REFUND_REQUIRED, Status.REFUND_SUBMITTED, Status.REFUNDED);
        Assertions
            .assertThat(refunded.getReservationId())
            .isNull();
        Assertions
            .assertThat(refunded.getRefundId())
            .isEqualTo("refund-late");
        Assertions
            .assertThat(count("SELECT COUNT(r) FROM Reservation r WHERE r.client.clientId = :id", stay.clientId()))
            .isZero();
        Mockito
            .verify(gateway, Mockito.times(1))
            .refund("tx-late", 60_000_000L, "ATL-refund-" + reference);
    }

    // ---------- I09. El mismo saldo pagado dos veces ----------

    @Test
    public void WompiBalance_receptionCollectedCashFirst_TheWompiChargeIsRefunded() {
        // arrange
        // Reserva pendiente de 600.000. El cliente abre el pago en línea y, mientras tanto, paga en recepción.
        Stay stay = prepareStay("Doble");
        Integer reservationId = bookingService
            .createReservation(request(stay.clientId(), stay.typeId(), stay.checkIn()))
            .reservation()
            .getReservationId();
        WompiCheckoutDTO checkout = wompi.startBalanceCheckout(reservationId, stay.clientId(), new BigDecimal("600000"));
        String reference = referenceIn(checkout);
        reservationService.addOperatorCashPayment(reservationId, stay.operatorId(), Payment
            .builder()
                .amount(new BigDecimal("600000"))
                .build());
        approve(reference, "tx-double", 60_000_000L);
        Mockito
            .doReturn(new RefundResult("refund-double", "APPROVED"))
            .when(gateway)
            .refund("tx-double", 60_000_000L, "ATL-refund-" + reference);

        // act
        wompi.verifyReturnedPayment(stay.clientId(), reference, "tx-double");
        WompiPayment refunded = awaitStatus(reference, Status.REFUNDED);

        // assert
        // Queda un solo cobro (el efectivo) y el de Wompi vuelve al cliente.
        ReservationDetailDTO detail = reservationService.readReservationDetails(reservationId);
        Assertions
            .assertThat(detail.payments())
            .singleElement()
            .satisfies(payment -> Assertions
                .assertThat(payment.paymentMethod())
                .isEqualTo("CASH"));
        Assertions
            .assertThat(detail.balance())
            .isEqualByComparingTo("0");
        Assertions
            .assertThat(detail
                .reservation()
                .getStatus())
            .isEqualTo(ReservationStatus.CONFIRMED);
        Assertions
            .assertThat(refunded.getRefundId())
            .isEqualTo("refund-double");
    }

    // ---------- I10. Webhook público por HTTP ----------

    @Test
    public void WompiWebhook_onlyCorrectlySignedEventsMoveMoneyAndOnlyOnce() throws Exception {
        // arrange
        Stay stay = prepareStay("Webhook");
        Integer reservationId = bookingService
            .createReservation(request(stay.clientId(), stay.typeId(), stay.checkIn()))
            .reservation()
            .getReservationId();
        String reference = referenceIn(wompi.startBalanceCheckout(reservationId, stay.clientId(), new BigDecimal("200000")));
        approve(reference, "tx-hook", 20_000_000L);
        ObjectNode valid = signedEvent("tx-hook", 20_000_000L);
        ObjectNode unsigned = valid.deepCopy();
        unsigned.remove("signature");
        ObjectNode forged = valid.deepCopy();
        ((ObjectNode) forged.path("signature")).put("checksum", "0".repeat(64));

        // act
        int unsignedStatus = postEvent(unsigned);
        int forgedStatus = postEvent(forged);
        int paymentsBeforeValid = reservationService
            .readReservationDetails(reservationId)
            .payments()
            .size();
        int firstDelivery = postEvent(valid);
        int repeatedDelivery = postEvent(valid);

        // assert
        // Sin firma o con firma falsa: 401 y nada cambia. Firmado: se aplica una vez aunque Wompi lo repita.
        Assertions
            .assertThat(unsignedStatus)
            .isEqualTo(401);
        Assertions
            .assertThat(forgedStatus)
            .isEqualTo(401);
        Assertions
            .assertThat(paymentsBeforeValid)
            .isZero();
        Assertions
            .assertThat(firstDelivery)
            .isEqualTo(200);
        Assertions
            .assertThat(repeatedDelivery)
            .isEqualTo(200);
        ReservationDetailDTO detail = reservationService.readReservationDetails(reservationId);
        Assertions
            .assertThat(detail.payments())
            .singleElement()
            .satisfies(payment -> Assertions
                .assertThat(payment.amount())
                .isEqualByComparingTo("200000"));
        Assertions
            .assertThat(detail.balance())
            .isEqualByComparingTo("400000");
        Assertions
            .assertThat(attempt(reference).getStatus())
            .isEqualTo(Status.APPROVED);
    }

    // ---------- Utilidades ----------

    private record Stay(Integer clientId, Integer typeId, Integer operatorId, LocalDate checkIn) { }

    /** Cliente, operario y un tipo de 300.000 la noche con una sola habitación, confirmados en la base. */
    private Stay prepareStay(String name) {
        return transactions.execute(status -> {
            HotelFixtures fixtures = new HotelFixtures(entityManager, roleService, null);
            RoomType type = fixtures.roomType("Wompi " + name, "300000.00", 2);
            fixtures.room(type, RoomStatus.AVAILABLE);
            Client client = fixtures.client(name.replace(" ", ""));
            Operator operator = fixtures.operator("Caja", fixtures.admin("Wompi Admin"));
            return new Stay(client.getClientId(), type.getRoomTypeId(), operator.getOperatorId(), timeService
                .getCurrentDate()
                .plusDays(30));
        });
    }

    /**
     * Retiene la habitación y abre el checkout firmado por el importe indicado, como Angular: el checkout
     * envía la habitación que devolvió la retención. Devuelve la referencia del intento.
     */
    private String startBooking(Stay stay, String amount) {
        LocalDate checkOut = stay
            .checkIn()
            .plusDays(2);
        ClientReferenceDTO client = new ClientReferenceDTO(stay.clientId());
        RoomTypeReferenceDTO type = new RoomTypeReferenceDTO(stay.typeId());
        RoomHoldDTO held = bookingService.holdRoom(new RoomHoldRequestDTO(stay.checkIn(), checkOut, 2, client,
                new BookingRoomReferenceDTO(type, null, true)));
        RoomHoldRequestDTO selection = new RoomHoldRequestDTO(stay.checkIn(), checkOut, 2, client,
                new BookingRoomReferenceDTO(type, held.roomId(), false));
        WompiCheckoutDTO checkout = wompi.startBookingCheckout(new WompiBookingRequestDTO(selection, List.of(),
                new BigDecimal(amount)));
        return referenceIn(checkout);
    }

    /** La referencia viaja en la URL firmada del checkout. */
    private static String referenceIn(WompiCheckoutDTO checkout) {
        String url = checkout.url();
        int start = url.indexOf("reference=") + "reference=".length();
        return url.substring(start, url.indexOf('&', start));
    }

    /** Wompi informa el cobro de esa referencia como aprobado por el importe indicado. */
    private void approve(String reference, String transactionId, long cents) {
        Mockito
            .doReturn(new Transaction(transactionId, reference, "APPROVED", cents, "COP"))
            .when(gateway)
            .readTransaction(transactionId);
    }

    private WompiPayment attempt(String reference) {
        return transactions.execute(status -> entityManager.find(WompiPayment.class, reference));
    }

    /** Ejecuta el procesador hasta que el intento llega al estado esperado o vence el plazo. */
    private WompiPayment awaitStatus(String reference, Status expected) {
        long deadline = System.currentTimeMillis() + 20_000;
        WompiPayment current = attempt(reference);
        while (current.getStatus() != expected && System.currentTimeMillis() < deadline) {
            wompi.processWompiPayments();
            try {
                Thread.sleep(200);
            } catch (InterruptedException interrupted) {
                Thread
                    .currentThread()
                    .interrupt();
                break;
            }
            current = attempt(reference);
        }
        Assertions
            .assertThat(current.getStatus())
            .isEqualTo(expected);
        return current;
    }

    private Long count(String query, Integer id) {
        return transactions.execute(status -> entityManager
            .createQuery(query, Long.class)
            .setParameter("id", id)
            .getSingleResult());
    }

    private static Reservation request(Integer clientId, Integer typeId, LocalDate checkIn) {
        return Reservation
            .builder()
                .client(Client
                    .builder()
                        .clientId(clientId)
                        .build())
                .room(Room
                    .builder()
                        .roomType(RoomType
                            .builder()
                                .roomTypeId(typeId)
                                .build())
                        .build())
                .checkInDate(checkIn)
                .checkOutDate(checkIn.plusDays(2))
                .guestCount(2)
                .build();
    }

    /** Evento transaction.updated firmado con el secreto de eventos, como lo envía Wompi. */
    private ObjectNode signedEvent(String transactionId, long cents) {
        long timestamp = Instant
            .now()
            .getEpochSecond();
        ObjectNode event = json.createObjectNode();
        event.put("event", "transaction.updated");
        event.put("environment", "test");
        event.put("timestamp", timestamp);
        ObjectNode transaction = event
            .putObject("data")
            .putObject("transaction");
        transaction.put("id", transactionId);
        transaction.put("status", "APPROVED");
        transaction.put("amount_in_cents", cents);
        ObjectNode signature = event.putObject("signature");
        signature
            .putArray("properties")
            .add("transaction.id")
            .add("transaction.status")
            .add("transaction.amount_in_cents");
        signature.put("checksum", sha256(transactionId + "APPROVED" + cents + timestamp + EVENT_SECRET));
        return event;
    }

    private int postEvent(ObjectNode event) throws Exception {
        return http
            .send(HttpRequest
                .newBuilder(URI.create("http://localhost:" + port + "/wompi/events"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(event)))
                .build(), HttpResponse.BodyHandlers.ofString())
            .statusCode();
    }

    private static String sha256(String value) {
        try {
            return HexFormat
                .of()
                .formatHex(MessageDigest
                    .getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
