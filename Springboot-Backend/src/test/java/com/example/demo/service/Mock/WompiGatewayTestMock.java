package com.example.demo.service.Mock;

import com.example.demo.dto.response.WompiCheckoutDTO;
import com.example.demo.entities.WompiPayment;
import com.example.demo.service.WompiGateway;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * U06. El webhook de Wompi es público: solo la firma prueba que el aviso viene de Wompi. Se usa la pasarela
 * real con secretos de prueba y sin red. Un evento bien firmado pasa; cualquier alteración responde 401
 * antes de consultar el cobro. La firma de integridad del checkout coincide con un valor calculado aparte.
 */
public class WompiGatewayTestMock {

    private static final String EVENT_SECRET = "test_events_secret";
    private static final String INTEGRITY_SECRET = "test_integrity_secret";
    private static final long TIMESTAMP = 1_781_000_000L;

    private final JsonMapper json = JsonMapper
        .builder()
        .build();
    private final WompiGateway gateway = new WompiGateway("pub_test_atlan", "prv_test_atlan", EVENT_SECRET,
            INTEGRITY_SECRET, "sandbox", "http://localhost:4200");

    @Test
    public void WompiGateway_validateEvent_CorrectlySignedEventIsAccepted() {
        // arrange
        ObjectNode event = signedEvent("test");

        // act + assert
        Assertions
            .assertThatCode(() -> gateway.validateEvent(event))
            .doesNotThrowAnyException();
    }

    @Test
    public void WompiGateway_validateEvent_AlteredAmountIsRejected() {
        // arrange
        // Alguien intercepta el aviso y cambia el importe después de firmarlo.
        ObjectNode event = signedEvent("test");
        ((ObjectNode) event
            .path("data")
            .path("transaction"))
            .put("amount_in_cents", 1);

        // act + assert
        assertUnauthorized(event);
    }

    @Test
    public void WompiGateway_validateEvent_ProductionEventIsRejectedInSandbox() {
        // arrange
        // La firma es correcta, pero el evento pertenece a otro ambiente de Wompi.
        ObjectNode event = signedEvent("prod");

        // act + assert
        assertUnauthorized(event);
    }

    @ParameterizedTest(name = "firma «{0}» se rechaza")
    @ValueSource(strings = { "", "abc", "zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz" })
    public void WompiGateway_validateEvent_MalformedChecksumIsRejected(String checksum) {
        // arrange
        ObjectNode event = signedEvent("test");
        ((ObjectNode) event.path("signature")).put("checksum", checksum);

        // act + assert
        assertUnauthorized(event);
    }

    @Test
    public void WompiGateway_validateEvent_SignedPropertyMissingFromTheEventIsRejected() {
        // arrange
        // La firma promete una propiedad que el cuerpo no trae: no se puede reconstruir el texto firmado.
        ObjectNode event = signedEvent("test");
        ((ArrayNode) event
            .path("signature")
            .path("properties"))
            .add("transaction.payment_method_type");

        // act + assert
        assertUnauthorized(event);
    }

    @Test
    public void WompiGateway_validateEvent_UnsignedEventIsRejected() {
        // arrange
        ObjectNode event = signedEvent("test");
        event.remove("signature");

        // act + assert
        assertUnauthorized(event);
    }

    @Test
    public void WompiGateway_validateEvent_MissingCredentialsMakeThePaymentUnavailable() {
        // arrange
        // Sin secretos configurados no se acepta ningún aviso, ni siquiera uno que parezca válido.
        WompiGateway unconfigured = new WompiGateway("", "", "", "", "sandbox", "http://localhost:4200");

        // act + assert
        Assertions
            .assertThatThrownBy(() -> unconfigured.validateEvent(signedEvent("test")))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(error -> Assertions
                .assertThat(((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    public void WompiGateway_checkout_SignsReferenceAmountCurrencyAndExpiration() {
        // arrange
        WompiPayment payment = WompiPayment
            .builder()
                .reference("ATL-checkout-1")
                .amountInCents(50_000_000L)
                .expiresAt(Instant.parse("2026-06-15T15:00:00Z"))
                .build();
        String expected = sha256("ATL-checkout-1" + "50000000" + "COP" + "2026-06-15T15:00:00Z" + INTEGRITY_SECRET);

        // act
        WompiCheckoutDTO checkout = gateway.checkout(payment);

        // assert
        // Wompi recalcula esta firma: si el navegador cambia el importe, el checkout no abre.
        Assertions
            .assertThat(checkout.url())
            .contains("signature:integrity=" + expected)
            .contains("amount-in-cents=50000000")
            .contains("reference=ATL-checkout-1")
            .contains("public-key=pub_test_atlan")
            .doesNotContain("prv_test_atlan")
            .doesNotContain(INTEGRITY_SECRET);
    }

    @Test
    public void WompiGateway_cents_ConvertsPesosWithoutLosingCentavos() {
        // act + assert
        Assertions
            .assertThat(WompiGateway.cents(new java.math.BigDecimal("1000000.00")))
            .isEqualTo(100_000_000L);
        Assertions
            .assertThat(WompiGateway.cents(new java.math.BigDecimal("150000.55")))
            .isEqualTo(15_000_055L);
    }

    private void assertUnauthorized(JsonNode event) {
        Assertions
            .assertThatThrownBy(() -> gateway.validateEvent(event))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(error -> Assertions
                .assertThat(((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    /** Evento transaction.updated firmado como lo firma Wompi: valores de las propiedades, timestamp y secreto. */
    private ObjectNode signedEvent(String environment) {
        String id = "15113-1781000000-12345";
        String status = "APPROVED";
        long amount = 50_000_000L;
        ObjectNode event = json.createObjectNode();
        event.put("event", "transaction.updated");
        event.put("environment", environment);
        event.put("timestamp", TIMESTAMP);
        ObjectNode transaction = event
            .putObject("data")
            .putObject("transaction");
        transaction.put("id", id);
        transaction.put("status", status);
        transaction.put("amount_in_cents", amount);
        ObjectNode signature = event.putObject("signature");
        signature
            .putArray("properties")
            .add("transaction.id")
            .add("transaction.status")
            .add("transaction.amount_in_cents");
        signature.put("checksum", sha256(id + status + amount + TIMESTAMP + EVENT_SECRET));
        return event;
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
