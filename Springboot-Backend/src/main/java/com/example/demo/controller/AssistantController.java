package com.example.demo.controller;

import com.example.demo.dto.request.AssistantChatRequestDTO;
import com.example.demo.dto.response.AssistantChatResponseDTO;
import com.example.demo.security.ResourceAccessService;
import com.example.demo.service.AssistantRateLimiter;
import com.example.demo.service.BookingAssistantService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Asistente de reservas de la landing (Gemini). Público; con sesión de cliente aplica sus beneficios. */
@RestController
@RequestMapping("/assistant")
public class AssistantController {
    private final BookingAssistantService assistant;
    private final AssistantRateLimiter limiter;
    private final ResourceAccessService access;

    public AssistantController(
        BookingAssistantService assistant,
        AssistantRateLimiter limiter,
        ResourceAccessService access
    ) {
        this.assistant = assistant;
        this.limiter = limiter;
        this.access = access;
    }

    @PostMapping("/chat")
    @Operation(
        summary = "Conversar con el asistente de reservas",
        description = "Público. Consulta el reloj del hotel, la disponibilidad, los servicios y cotiza con las reglas de "
            + "BookingService. Con sesión de cliente, la cotización aplica sus beneficios. No crea ni paga reservas: "
            + "selection trae la cotización para continuar en /book-now. 503 si Gemini no está disponible."
    )
    public AssistantChatResponseDTO chat(
        @Valid @RequestBody AssistantChatRequestDTO request,
        HttpServletRequest http
    ) {
        Integer userId = access.actingUserId();
        limiter.check(userId != null ? "user:" + userId : "ip:" + http.getRemoteAddr());
        return assistant.chat(request);
    }
}
