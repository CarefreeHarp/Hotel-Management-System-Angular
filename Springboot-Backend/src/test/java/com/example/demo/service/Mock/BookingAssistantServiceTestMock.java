package com.example.demo.service.Mock;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.dto.request.AssistantChatRequestDTO;
import com.example.demo.dto.response.AssistantChatResponseDTO;
import com.example.demo.dto.response.BookingQuoteDTO;
import com.example.demo.dto.response.QuoteRoomTypeDTO;
import com.example.demo.entities.Client;
import com.example.demo.exception.FieldException;
import com.example.demo.repository.ClientRepository;
import com.example.demo.security.ResourceAccessService;
import com.example.demo.service.AssistantRateLimiter;
import com.example.demo.service.BookingAssistantService;
import com.example.demo.service.BookingService;
import com.example.demo.service.GeminiClient;
import com.example.demo.service.TimeService;
import com.example.demo.service.interfaces.ServiceService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Prueba el asistente con Gemini simulado: no hay red ni Spring. Comprueba que los precios salen de
 * BookingService, que el cliente se toma de la sesión y nunca del modelo, y que la conversación con las
 * herramientas respeta el formato que exige Gemini 3.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class BookingAssistantServiceTestMock {
    private static final JsonMapper JSON = JsonMapper
        .builder()
        .build();
    private static final LocalDate CHECK_IN = LocalDate.of(2026, 12, 4);
    private static final LocalDate CHECK_OUT = LocalDate.of(2026, 12, 6);

    @Mock
    private GeminiClient gemini;
    @Mock
    private BookingService booking;
    @Mock
    private ServiceService services;
    @Mock
    private TimeService time;
    @Mock
    private ClientRepository clients;
    @Mock
    private ResourceAccessService access;
    @InjectMocks
    private BookingAssistantService assistant;

    @BeforeEach
    public void setUp() {
        when(time.getCurrentDateTime()).thenReturn(LocalDateTime.of(2026, 11, 22, 10, 0));
    }

    // ---------- Cotización ----------

    @Test
    public void BookingAssistant_quote_UsesSessionClientAndIgnoresModelArguments() {
        // arrange
        // La cuenta 7 es el cliente 70. El modelo intenta además enviar otro clientId.
        when(access.actingUserId()).thenReturn(7);
        when(clients.findByUser_Id(7)).thenReturn(Optional.of(Client
            .builder()
            .clientId(70)
            .build()));
        when(booking.quoteReservation(eq(2), eq(CHECK_IN), eq(CHECK_OUT), eq(2), anyList(), eq(70)))
            .thenReturn(quote(true));
        when(gemini.generate(any()))
            .thenReturn(call("quote_stay", """
                {"roomTypeId": 2, "checkIn": "2026-12-04", "checkOut": "2026-12-06", "guests": 2,
                 "serviceIds": [5], "clientId": 999}
                """))
            .thenReturn(text("Deluxe Room for two nights: COP 576,000 with your AtlanPlus+ benefit."));

        // act
        AssistantChatResponseDTO response = assistant.chat(request("Precio de la Deluxe el próximo fin de semana"));

        // assert
        // El importe y el botón salen de la cotización real, no del texto del modelo.
        verify(booking).quoteReservation(2, CHECK_IN, CHECK_OUT, 2, List.of(5), 70);
        Assertions
            .assertThat(response.reply())
            .contains("Deluxe Room");
        Assertions
            .assertThat(response.selection())
            .isNotNull();
        Assertions
            .assertThat(response
                .selection()
                .roomTypeId())
            .isEqualTo(2);
        Assertions
            .assertThat(response
                .selection()
                .total())
            .isEqualByComparingTo("576000.00");
        Assertions
            .assertThat(response
                .selection()
                .discountApplied())
            .isTrue();
    }

    @Test
    public void BookingAssistant_quote_AnonymousVisitorQuotesWithoutClient() {
        // arrange
        when(access.actingUserId()).thenReturn(null);
        when(booking.quoteReservation(any(), any(), any(), any(), anyList(), isNull())).thenReturn(quote(false));
        when(gemini.generate(any()))
            .thenReturn(call("quote_stay", """
                {"roomTypeId": "2", "checkIn": "2026-12-04", "checkOut": "2026-12-06", "guests": 2.0}
                """))
            .thenReturn(text("COP 720,000."));

        // act
        AssistantChatResponseDTO response = assistant.chat(request("¿Cuánto cuesta?"));

        // assert
        // Números enviados como texto o con decimales también se aceptan; sin sesión no hay beneficio.
        verify(booking).quoteReservation(2, CHECK_IN, CHECK_OUT, 2, List.of(), null);
        Assertions
            .assertThat(response
                .selection()
                .discountApplied())
            .isFalse();
    }

    // ---------- Formato de la conversación con Gemini ----------

    @Test
    @SuppressWarnings("unchecked")
    public void BookingAssistant_toolErrors_ReturnToTheModelWithTheModelTurnUnchanged() {
        // arrange
        when(booking.listAvailableRoomTypes(CHECK_IN, CHECK_OUT, 9)).thenThrow(new FieldException(
            HttpStatus.BAD_REQUEST, "guestCount", "No bookable room can accommodate 9 guests. The maximum is 6."));
        when(gemini.generate(any()))
            .thenReturn(call("search_availability", """
                {"checkIn": "2026-12-04", "checkOut": "2026-12-06", "guests": 9}
                """))
            .thenReturn(text("The maximum is 6 guests per room."));

        // act
        assistant.chat(request("Habitación para 9"));

        // assert
        ArgumentCaptor<Map<String, Object>> bodies = ArgumentCaptor.forClass(Map.class);
        verify(gemini, times(2)).generate(bodies.capture());
        List<Object> contents = (List<Object>) bodies
            .getAllValues()
            .get(1)
            .get("contents");
        // El turno del modelo se reenvía tal cual, con su thoughtSignature.
        JsonNode modelTurn = (JsonNode) contents.get(1);
        Assertions
            .assertThat(modelTurn
                .path("parts")
                .path(0)
                .path("thoughtSignature")
                .asString())
            .isEqualTo("signature-1");
        // El error de negocio vuelve al modelo como resultado de la herramienta, con el id de la llamada.
        Map<String, Object> toolTurn = (Map<String, Object>) contents.get(2);
        Map<String, Object> functionResponse = (Map<String, Object>) ((Map<String, Object>) ((List<Object>) toolTurn
            .get("parts"))
            .get(0))
            .get("functionResponse");
        Assertions
            .assertThat(functionResponse)
            .containsEntry("name", "search_availability")
            .containsEntry("id", "call-1");
        Assertions
            .assertThat((Map<String, Object>) functionResponse.get("response"))
            .containsEntry("error", "No bookable room can accommodate 9 guests. The maximum is 6.");
    }

    @Test
    @SuppressWarnings("unchecked")
    public void BookingAssistant_endlessToolCalls_LastRoundForbidsTools() {
        // arrange
        // El modelo insiste en consultar el reloj: el asistente no puede quedarse en un bucle.
        when(gemini.generate(any())).thenReturn(call("get_hotel_time", "{}"));

        // act
        AssistantChatResponseDTO response = assistant.chat(request("Hola"));

        // assert
        ArgumentCaptor<Map<String, Object>> bodies = ArgumentCaptor.forClass(Map.class);
        verify(gemini, times(5)).generate(bodies.capture());
        Assertions
            .assertThat(bodies
                .getAllValues()
                .get(4))
            .containsEntry("toolConfig", Map.of("functionCallingConfig", Map.of("mode", "NONE")));
        Assertions
            .assertThat(bodies
                .getAllValues()
                .get(0))
            .doesNotContainKey("toolConfig");
        Assertions
            .assertThat(response.selection())
            .isNull();
    }

    @Test
    public void BookingAssistant_lastMessageFromAssistant_IsRejected() {
        // arrange
        AssistantChatRequestDTO request = new AssistantChatRequestDTO(
            List.of(new AssistantChatRequestDTO.Message("assistant", "Hola")),
            "es",
            null
        );

        // act + assert
        Assertions
            .assertThatThrownBy(() -> assistant.chat(request))
            .isInstanceOfSatisfying(ResponseStatusException.class, error -> Assertions
                .assertThat(error.getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST));
    }

    // ---------- Disponibilidad del servicio ----------

    @Test
    public void GeminiClient_withoutKey_IsUnavailable() {
        // arrange
        GeminiClient client = new GeminiClient("", "gemini-3.5-flash-lite", "http://localhost:1");

        // act + assert
        Assertions
            .assertThat(client.isConfigured())
            .isFalse();
        Assertions
            .assertThatThrownBy(() -> client.generate(Map.of()))
            .isInstanceOfSatisfying(ResponseStatusException.class, error -> Assertions
                .assertThat(error.getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    public void AssistantRateLimiter_limitsEachVisitorSeparately() {
        // arrange
        AssistantRateLimiter limiter = new AssistantRateLimiter();
        for (int message = 0; message < 20; message++) {
            limiter.check("ip:1");
        }

        // act + assert
        Assertions
            .assertThatThrownBy(() -> limiter.check("ip:1"))
            .isInstanceOfSatisfying(ResponseStatusException.class, error -> Assertions
                .assertThat(error.getStatusCode())
                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        // Otro visitante conserva su propio cupo.
        Assertions
            .assertThatCode(() -> limiter.check("ip:2"))
            .doesNotThrowAnyException();
    }

    // ---------- Datos de prueba ----------

    private static AssistantChatRequestDTO request(String text) {
        return new AssistantChatRequestDTO(List.of(new AssistantChatRequestDTO.Message("user", text)), "es", null);
    }

    private static BookingQuoteDTO quote(boolean discount) {
        BigDecimal subtotal = new BigDecimal("720000.00");
        return new BookingQuoteDTO(
            new QuoteRoomTypeDTO("Deluxe Room", new BigDecimal("360000.00"), "https://example.com/deluxe.jpg"),
            CHECK_IN,
            CHECK_OUT,
            2,
            2,
            subtotal,
            List.of(),
            subtotal,
            discount ? new BigDecimal("576000.00") : subtotal,
            discount
        );
    }

    /** Respuesta de Gemini con una llamada a herramienta, como la devuelve generateContent. */
    private static JsonNode call(String name, String args) {
        return JSON.readTree("""
            {"candidates": [{"content": {"role": "model", "parts": [
              {"functionCall": {"name": "%s", "args": %s, "id": "call-1"}, "thoughtSignature": "signature-1"}
            ]}}]}
            """.formatted(name, args));
    }

    private static JsonNode text(String reply) {
        return JSON.readTree("""
            {"candidates": [{"content": {"role": "model", "parts": [{"text": %s}]}}]}
            """.formatted(JSON.writeValueAsString(reply)));
    }
}
