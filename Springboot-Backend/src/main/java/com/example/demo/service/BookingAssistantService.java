package com.example.demo.service;

import com.example.demo.dto.request.AssistantChatRequestDTO;
import com.example.demo.dto.response.AssistantChatResponseDTO;
import com.example.demo.dto.response.BookingQuoteDTO;
import com.example.demo.dto.response.QuoteServiceDTO;
import com.example.demo.dto.response.RoomTypeAvailabilityDTO;
import com.example.demo.dto.response.ServiceCatalogDTO;
import com.example.demo.entities.Client;
import com.example.demo.repository.ClientRepository;
import com.example.demo.security.ResourceAccessService;
import com.example.demo.service.interfaces.ServiceService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/**
 * Asistente de reservas. Gemini conversa y decide qué consultar; las respuestas de disponibilidad,
 * servicios y precios salen siempre de BookingService y del catálogo, con las mismas reglas del flujo
 * /book-now. El asistente no crea ni paga reservas: devuelve una selección cotizada para continuar allí.
 *
 * No es transaccional: cada consulta usa la transacción de su servicio y la espera a Gemini no retiene
 * conexiones de la base de datos.
 */
@Service
public class BookingAssistantService {
    // Mensajes recientes que se envían al modelo y vueltas máximas de herramientas por mensaje del huésped.
    static final int MAX_HISTORY = 12;
    static final int MAX_ROUNDS = 5;
    private static final Map<String, String> LANGUAGES = Map.of(
        "en", "English",
        "es", "Spanish",
        "fr", "French",
        "pt", "Portuguese",
        "ru", "Russian",
        "zh", "Simplified Chinese",
        "ar", "Arabic",
        "he", "Hebrew"
    );

    private final GeminiClient gemini;
    private final BookingService booking;
    private final ServiceService services;
    private final TimeService time;
    private final ClientRepository clients;
    private final ResourceAccessService access;

    public BookingAssistantService(
        GeminiClient gemini,
        BookingService booking,
        ServiceService services,
        TimeService time,
        ClientRepository clients,
        ResourceAccessService access
    ) {
        this.gemini = gemini;
        this.booking = booking;
        this.services = services;
        this.time = time;
        this.clients = clients;
        this.access = access;
    }

    /** Estado de un mensaje: el cliente de la sesión y la última cotización real obtenida. */
    private static final class Turn {
        private final Integer clientId;
        private AssistantChatResponseDTO.Selection selection;

        private Turn(Integer clientId) {
            this.clientId = clientId;
        }
    }

    public AssistantChatResponseDTO chat(AssistantChatRequestDTO request) {
        List<AssistantChatRequestDTO.Message> messages = request.messages();
        if (!"user".equals(messages
            .get(messages.size() - 1)
            .role())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The last message must be from the guest.");
        }
        Turn turn = new Turn(currentClientId());
        List<Object> contents = history(messages);
        String system = systemInstruction(request);
        for (int round = 0; round < MAX_ROUNDS; round++) {
            // En la última vuelta se prohíben las herramientas: el modelo debe responder con lo que ya sabe.
            JsonNode response = gemini.generate(body(system, contents, round == MAX_ROUNDS - 1));
            JsonNode content = response
                .path("candidates")
                .path(0)
                .path("content");
            List<JsonNode> calls = new ArrayList<>();
            StringBuilder text = new StringBuilder();
            for (JsonNode part : content.path("parts")) {
                if (part.has("functionCall")) {
                    calls.add(part.get("functionCall"));
                } else if (part.has("text") && !part
                    .path("thought")
                    .asBoolean(false)) {
                    text.append(part
                        .get("text")
                        .asString());
                }
            }
            if (calls.isEmpty()) {
                return new AssistantChatResponseDTO(text
                    .toString()
                    .trim(), turn.selection);
            }
            // El turno del modelo vuelve tal cual, con su thoughtSignature: Gemini 3 lo exige para continuar.
            contents.add(content);
            List<Object> results = new ArrayList<>();
            for (JsonNode call : calls) {
                Map<String, Object> result = new LinkedHashMap<>();
                String name = call
                    .path("name")
                    .asString();
                result.put("name", name);
                if (call.hasNonNull("id")) {
                    result.put("id", call
                        .get("id")
                        .asString());
                }
                result.put("response", execute(name, call.path("args"), turn));
                results.add(Map.of("functionResponse", result));
            }
            contents.add(Map.of("role", "user", "parts", results));
        }
        return new AssistantChatResponseDTO("", turn.selection);
    }

    /** Perfil de cliente de la sesión, o null para visitantes y personal. Nunca se acepta desde la petición. */
    private Integer currentClientId() {
        Integer userId = access.actingUserId();
        return userId == null ? null : clients
            .findByUser_Id(userId)
            .map(Client::getClientId)
            .orElse(null);
    }

    /** Últimos mensajes con los roles de Gemini. La conversación debe empezar por el huésped. */
    private List<Object> history(List<AssistantChatRequestDTO.Message> messages) {
        List<AssistantChatRequestDTO.Message> recent = messages.subList(
            Math.max(0, messages.size() - MAX_HISTORY),
            messages.size()
        );
        List<Object> contents = new ArrayList<>();
        for (AssistantChatRequestDTO.Message message : recent) {
            if (contents.isEmpty() && !"user".equals(message.role())) {
                continue;
            }
            contents.add(Map.of(
                "role", "user".equals(message.role()) ? "user" : "model",
                "parts", List.of(Map.of("text", message
                    .text()
                    .trim()))
            ));
        }
        return contents;
    }

    private String systemInstruction(AssistantChatRequestDTO request) {
        LocalDateTime now = time.getCurrentDateTime();
        String language = LANGUAGES.getOrDefault(request.language(), "English");
        StringBuilder text = new StringBuilder("""
            You are the booking assistant of Atlan Suites, a fictitious luxury hotel on Marina Bay, Singapore.
            Prices are in Colombian pesos (COP).
            Today in the hotel is %s, %s, %s (hotel clock). Interpret relative dates such as "this weekend"
            or "tomorrow" from this date; call get_hotel_time if you need it again.
            Rules:
            - Never invent room types, availability, services or prices. Use the tools and only report what they return.
            - To give a price, call quote_stay with a roomTypeId returned by search_availability and serviceIds
              returned by list_services. The page shows that result in a quote card with a button to continue the
              booking; tell the guest, in their language, to press the button on the card below to review, confirm
              and pay. Do not quote the button label in English. You cannot create, confirm, cancel or pay reservations.
            - Check-in cannot be in the past or more than 2 years ahead, and a stay can have at most 90 nights.
            - If dates or the number of guests are missing, ask for them briefly, one question at a time.
            - Never ask for names, emails, documents, phone numbers or card details.
            - If a quote has discountApplied true, mention the AtlanPlus+ 20%% benefit.
            - If a tool returns an error, explain it simply and suggest an alternative.
            - Reply in %s, in at most four short sentences of plain text, without markdown.
            """.formatted(
            now
                .getDayOfWeek()
                .name(),
            now.toLocalDate(),
            now.format(DateTimeFormatter.ofPattern("HH:mm")),
            language
        ));
        AssistantChatRequestDTO.Selection selection = request.selection();
        if (selection != null && selection.roomTypeId() != null) {
            text.append("""
                The guest currently sees this selection on the page (quote it again before giving a price):
                roomTypeId %s, check-in %s, check-out %s, guests %s, serviceIds %s.
                """.formatted(
                selection.roomTypeId(),
                selection.checkIn(),
                selection.checkOut(),
                selection.guests(),
                selection.serviceIds() == null ? List.of() : selection.serviceIds()
            ));
        }
        return text.toString();
    }

    private Map<String, Object> body(String system, List<Object> contents, boolean finalRound) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", system))));
        body.put("contents", contents);
        body.put("tools", List.of(Map.of("functionDeclarations", tools())));
        if (finalRound) {
            body.put("toolConfig", Map.of("functionCallingConfig", Map.of("mode", "NONE")));
        }
        return body;
    }

    private List<Map<String, Object>> tools() {
        Map<String, Object> date = Map.of("type", "string", "description", "Date as YYYY-MM-DD");
        Map<String, Object> guests = Map.of("type", "integer", "description", "Number of guests, at least 1");
        return List.of(
            Map.of(
                "name", "get_hotel_time",
                "description", "Current date, weekday and time on the hotel clock.",
                "parameters", Map.of("type", "object", "properties", Map.of())
            ),
            Map.of(
                "name", "search_availability",
                "description", "Room types with free rooms for the whole stay and the number of guests.",
                "parameters", Map.of(
                    "type", "object",
                    "properties", Map.of("checkIn", date, "checkOut", date, "guests", guests),
                    "required", List.of("checkIn", "checkOut", "guests")
                )
            ),
            Map.of(
                "name", "list_services",
                "description", "Active optional services (breakfast, spa, transfers...) with their price per stay.",
                "parameters", Map.of("type", "object", "properties", Map.of())
            ),
            Map.of(
                "name", "quote_stay",
                "description", "Official price of a stay with the hotel rules, including the signed-in guest's benefits.",
                "parameters", Map.of(
                    "type", "object",
                    "properties", Map.of(
                        "roomTypeId", Map.of("type", "integer", "description", "roomTypeId from search_availability"),
                        "checkIn", date,
                        "checkOut", date,
                        "guests", guests,
                        "serviceIds", Map.of(
                            "type", "array",
                            "items", Map.of("type", "integer"),
                            "description", "serviceId values from list_services; empty for no services"
                        )
                    ),
                    "required", List.of("roomTypeId", "checkIn", "checkOut", "guests")
                )
            )
        );
    }

    /** Ejecuta una herramienta. Los errores de negocio vuelven al modelo como texto para que los explique. */
    private Map<String, Object> execute(String name, JsonNode args, Turn turn) {
        try {
            return switch (name) {
                case "get_hotel_time" -> hotelTime();
                case "search_availability" -> searchAvailability(args);
                case "list_services" -> listServices();
                case "quote_stay" -> quote(args, turn);
                default -> Map.of("error", "Unknown tool " + name + ".");
            };
        } catch (ResponseStatusException error) {
            return Map.of("error", error.getReason() == null ? "The request is not valid." : error.getReason());
        } catch (IllegalArgumentException error) {
            return Map.of("error", error.getMessage());
        }
    }

    private Map<String, Object> hotelTime() {
        LocalDateTime now = time.getCurrentDateTime();
        return Map.of(
            "date", now
                .toLocalDate()
                .toString(),
            "weekday", now
                .getDayOfWeek()
                .name(),
            "time", now.format(DateTimeFormatter.ofPattern("HH:mm"))
        );
    }

    private Map<String, Object> searchAvailability(JsonNode args) {
        List<Map<String, Object>> types = new ArrayList<>();
        for (RoomTypeAvailabilityDTO option : booking.listAvailableRoomTypes(
            date(args, "checkIn"),
            date(args, "checkOut"),
            integer(args, "guests")
        )) {
            Map<String, Object> type = new LinkedHashMap<>();
            type.put("roomTypeId", option
                .roomType()
                .getRoomTypeId());
            type.put("name", option
                .roomType()
                .getName());
            type.put("description", option
                .roomType()
                .getDescription());
            type.put("maxGuests", option
                .roomType()
                .getMaxCapacity());
            type.put("nightlyPrice", option
                .roomType()
                .getNightlyPrice());
            type.put("availableRooms", option.availableRooms());
            types.add(type);
        }
        return Map.of("roomTypes", types);
    }

    private Map<String, Object> listServices() {
        List<Map<String, Object>> catalog = new ArrayList<>();
        for (ServiceCatalogDTO service : services.listCatalog()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("serviceId", service.getServiceId());
            item.put("name", service.getName());
            item.put("category", service.getCategory());
            item.put("price", service.getPrice());
            item.put("summary", service.getSummary() == null ? "" : service.getSummary());
            catalog.add(item);
        }
        return Map.of("services", catalog);
    }

    /** Cotiza con el cliente de la sesión: el beneficio de AtlanPlus+ nunca depende de lo que diga el modelo. */
    private Map<String, Object> quote(JsonNode args, Turn turn) {
        Integer roomTypeId = integer(args, "roomTypeId");
        List<Integer> serviceIds = new ArrayList<>();
        for (JsonNode id : args.path("serviceIds")) {
            serviceIds.add(id.asInt());
        }
        BookingQuoteDTO quote = booking.quoteReservation(
            roomTypeId,
            date(args, "checkIn"),
            date(args, "checkOut"),
            integer(args, "guests"),
            serviceIds,
            turn.clientId
        );
        turn.selection = AssistantChatResponseDTO.Selection.fromQuote(roomTypeId, quote);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("roomType", quote
            .roomType()
            .name());
        result.put("checkIn", quote
            .checkInDate()
            .toString());
        result.put("checkOut", quote
            .checkOutDate()
            .toString());
        result.put("guests", quote.guestCount());
        result.put("nights", quote.nights());
        result.put("stayTotal", quote.stayTotal());
        result.put("services", quote
            .services()
            .stream()
            .map(QuoteServiceDTO::name)
            .toList());
        result.put("subtotal", quote.subtotal());
        result.put("total", quote.total());
        result.put("discountApplied", quote.discountApplied());
        result.put("currency", "COP");
        return result;
    }

    private static LocalDate date(JsonNode args, String name) {
        try {
            return LocalDate.parse(args
                .path(name)
                .asString());
        } catch (DateTimeParseException error) {
            throw new IllegalArgumentException("Use " + name + " as YYYY-MM-DD.");
        }
    }

    // El modelo a veces envía los números como texto o con decimales: se aceptan si son enteros válidos.
    private static Integer integer(JsonNode args, String name) {
        JsonNode value = args.path(name);
        try {
            if (value.isNumber()) {
                return value.asInt();
            }
            return Integer.valueOf(value
                .asString()
                .trim());
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Give " + name + " as a whole number.");
        }
    }
}
