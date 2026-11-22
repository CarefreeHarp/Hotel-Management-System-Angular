package com.example.demo.service;

import com.example.demo.dto.request.WompiSubscriptionRequestDTO;
import com.example.demo.dto.response.WompiCardConfigDTO;
import com.example.demo.dto.response.WompiCheckoutDTO;
import com.example.demo.entities.WompiPayment;
import com.example.demo.entities.WompiPayment.Kind;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

@Component
public class WompiGateway {
    public static final String CURRENCY = "COP";
    private final String publicKey;
    private final String privateKey;
    private final String eventSecret;
    private final String integritySecret;
    private final String frontendUrl;
    private final String apiUrl;
    private final boolean sandbox;
    private final RestClient http;

    public WompiGateway(
        @Value("${app.wompi.public-key}") String publicKey,
        @Value("${app.wompi.private-key}") String privateKey,
        @Value("${app.wompi.event-secret}") String eventSecret,
        @Value("${app.wompi.integrity-secret}") String integritySecret,
        @Value("${app.wompi.environment}") String environment,
        @Value("${app.frontend-url}") String frontendUrl
    ) {
        if (!"sandbox".equals(environment) && !"production".equals(environment)) {
            throw new IllegalArgumentException("WOMPI_ENVIRONMENT must be sandbox or production.");
        }
        this.sandbox = "sandbox".equals(environment);
        this.publicKey = publicKey.strip();
        this.privateKey = privateKey.strip();
        this.eventSecret = eventSecret.strip();
        this.integritySecret = integritySecret.strip();
        this.frontendUrl = frontendUrl;
        this.apiUrl = sandbox ? "https://sandbox.wompi.co/v1" : "https://production.wompi.co/v1";

        // El tiempo de espera de red limita cada intento. Los estados inciertos se conservan en la base.
        HttpClient client = HttpClient
            .newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(client);
        requests.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient
            .builder()
            .baseUrl(apiUrl)
            .requestFactory(requests)
            .build();
    }

    public static long cents(BigDecimal amount) {
        return amount
            .movePointRight(2)
            .longValueExact();
    }

    /** Firma los datos fijados en el servidor y devuelve una URL de checkout sin credenciales privadas. */
    public WompiCheckoutDTO checkout(WompiPayment payment) {
        requireConfiguration();
        String expires = payment
            .getExpiresAt()
            .toString();
        String signature = integrity(
            payment,
            expires
        );
        String redirect = UriComponentsBuilder
            .fromUriString(frontendUrl)
            .path("/profile")
            .queryParam("reference", payment.getReference())
            .build()
            .toUriString();
        String url = UriComponentsBuilder
            .fromUriString("https://checkout.wompi.co/p/")
            .queryParam("public-key", publicKey)
            .queryParam("reference", payment.getReference())
            .queryParam("currency", CURRENCY)
            .queryParam("amount-in-cents", payment.getAmountInCents())
            .queryParam("expiration-time", expires)
            .queryParam("signature:integrity", signature)
            .queryParam("redirect-url", "{redirect}")
            .encode()
            .buildAndExpand(redirect)
            .toUriString();
        return new WompiCheckoutDTO(
            url,
            payment.getExpiresAt()
        );
    }

    /** Obtiene los documentos y los tokens de aceptación al presentar el registro del medio de pago. */
    public WompiCardConfigDTO readCardConfiguration() {
        requireConfiguration();
        JsonNode merchant = response(() -> http
            .get()
            .uri("/merchants/{publicKey}", publicKey)
            .retrieve()
            .body(JsonNode.class));
        JsonNode acceptance = merchant.path("presigned_acceptance");
        JsonNode personalData = merchant.path("presigned_personal_data_auth");
        return new WompiCardConfigDTO(
            publicKey,
            apiUrl,
            requiredText(acceptance, "acceptance_token"),
            requiredText(acceptance, "permalink"),
            requiredText(personalData, "acceptance_token"),
            requiredText(personalData, "permalink")
        );
    }

    /** Intercambia el token emitido por Wompi por una fuente reutilizable. El servidor nunca recibe la tarjeta. */
    public Long createCardSource(
        String email,
        WompiSubscriptionRequestDTO authorization
    ) {
        requireConfiguration();
        JsonNode source = post(
            "/payment_sources",
            Map.of(
                "type", "CARD",
                "token", authorization.cardToken(),
                "customer_email", email,
                "acceptance_token", authorization.acceptanceToken(),
                "accept_personal_auth", authorization.personalDataToken()
            )
        );
        long id = source.path("id").asLong();
        if (id <= 0 || !"AVAILABLE".equals(source.path("status").asString())) {
            throw new ResponseStatusException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "Wompi could not authorize this payment method."
            );
        }
        return id;
    }

    /** La referencia existe en la base antes de crear el cargo. Un reintento conserva la misma referencia. */
    public Transaction createSourceTransaction(
        WompiPayment payment,
        String email
    ) {
        requireConfiguration();
        return transaction(post(
            "/transactions",
            Map.of(
                "amount_in_cents", payment.getAmountInCents(),
                "currency", CURRENCY,
                "customer_email", email,
                "reference", payment.getReference(),
                "signature", integrity(payment, ""),
                "payment_source_id", payment.getPaymentSourceId(),
                "payment_method", Map.of("installments", 1),
                "recurrent", payment.getKind() == Kind.RENEW
            )
        ));
    }

    public Transaction readTransaction(String id) {
        requireConfiguration();
        return transaction(response(() -> http
            .get()
            .uri("/transactions/{id}", id)
            .headers(headers -> headers.setBearerAuth(privateKey))
            .retrieve()
            .body(JsonNode.class)));
    }

    /** Solo reembolsa el cobro verificado por la API. El resultado se concilia con la referencia original. */
    public RefundResult refund(
        String transactionId,
        long amountInCents,
        String reference
    ) {
        requireConfiguration();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("transaction_id", transactionId);
        body.put("amount_in_cents", amountInCents);
        body.put("reference", reference);
        body.put("reason", "Atlan Suites reservation refund");
        if (sandbox) {
            body.put("test_scenario", "approved");
        }
        JsonNode refund = post("/refunds", body);
        return new RefundResult(
            optionalText(refund, "v2_refund_id"),
            requiredText(refund, "status")
        );
    }

    /** El secreto de eventos autentica el aviso. Los datos del cobro se contrastan aparte con la API. */
    public void validateEvent(JsonNode event) {
        requireConfiguration();
        JsonNode signature = event.path("signature");
        JsonNode signedProperties = signature.path("properties");
        JsonNode timestamp = event.path("timestamp");
        String checksum = signature.path("checksum").asString();
        if (!signedProperties.isArray() || signedProperties.size() == 0 || !timestamp.isIntegralNumber()
                || !checksum.matches("[a-fA-F0-9]{64}")) {
            throw invalidEvent();
        }
        StringBuilder source = new StringBuilder();
        for (JsonNode property : signedProperties) {
            if (!property.isString()) {
                throw invalidEvent();
            }
            JsonNode value = event.path("data");
            for (String name : property.asString().split("\\.", -1)) {
                value = value.path(name);
            }
            if (value.isMissingNode() || value.isNull() || (value.isObject() || value.isArray())) {
                throw invalidEvent();
            }
            source.append(value.asString());
        }
        source.append(timestamp.asLong()).append(eventSecret);
        byte[] expected = HexFormat.of().parseHex(sha256(source.toString()));
        byte[] received = HexFormat.of().parseHex(checksum);
        if (!MessageDigest.isEqual(expected, received)) {
            throw invalidEvent();
        }
        String expectedEnvironment = sandbox ? "test" : "prod";
        if (!expectedEnvironment.equals(event.path("environment").asString())) {
            throw invalidEvent();
        }
    }

    private String integrity(
        WompiPayment payment,
        String expiration
    ) {
        return sha256(payment.getReference() + payment.getAmountInCents() + CURRENCY + expiration + integritySecret);
    }

    private JsonNode post(
        String path,
        Map<String, Object> body
    ) {
        return response(() -> http
            .post()
            .uri(path)
            .headers(headers -> headers.setBearerAuth(privateKey))
            .body(body)
            .retrieve()
            .body(JsonNode.class));
    }

    private JsonNode response(Supplier<JsonNode> request) {
        try {
            JsonNode result = request.get();
            if (result == null || !result.path("data").isObject()) {
                throw providerUnavailable();
            }
            return result.path("data");
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().isSameCodeAs(HttpStatus.UNPROCESSABLE_ENTITY)) {
                throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Wompi could not accept this request."
                );
            }
            throw providerUnavailable();
        } catch (RestClientException exception) {
            // La respuesta del proveedor puede contener datos personales. Se omite del error HTTP y del log.
            throw providerUnavailable();
        }
    }

    private static Transaction transaction(JsonNode data) {
        JsonNode amount = data.path("amount_in_cents");
        if (!amount.isIntegralNumber() || amount.asLong() <= 0) {
            throw providerUnavailable();
        }
        return new Transaction(
            requiredText(data, "id"),
            requiredText(data, "reference"),
            requiredText(data, "status"),
            amount.asLong(),
            requiredText(data, "currency")
        );
    }

    private void requireConfiguration() {
        String prefix = sandbox ? "test_" : "prod_";
        if (!publicKey.startsWith("pub_" + prefix)
                || !privateKey.startsWith("prv_" + prefix)
                || eventSecret.isBlank() || integritySecret.isBlank()) {
            throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Wompi credentials for the configured environment are incomplete."
            );
        }
    }

    private static String requiredText(
        JsonNode node,
        String property
    ) {
        String value = optionalText(node, property);
        if (value == null) {
            throw providerUnavailable();
        }
        return value;
    }

    private static String optionalText(
        JsonNode node,
        String property
    ) {
        JsonNode value = node.path(property);
        return value.isString() && !value.asString().isBlank() ? value.asString() : null;
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest
                .getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat
                .of()
                .formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private static ResponseStatusException invalidEvent() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Wompi event.");
    }

    private static ResponseStatusException providerUnavailable() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to verify the payment with Wompi.");
    }

    public record Transaction(
        String id,
        String reference,
        String status,
        long amountInCents,
        String currency
    ) {}

    public record RefundResult(
        String id,
        String status
    ) {}
}
