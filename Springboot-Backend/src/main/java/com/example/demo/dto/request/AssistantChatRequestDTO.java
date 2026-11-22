package com.example.demo.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * Turno del asistente de reservas. El servidor no guarda la conversación: Angular envía los últimos
 * mensajes y la selección que mostró. La identidad no viaja aquí: se toma del JWT si existe.
 */
public record AssistantChatRequestDTO(
    @NotEmpty(message = "Write a message.")
    @Size(max = 20, message = "The conversation is too long.")
    List<@Valid Message> messages,
    // Idioma de la página (en, es, fr, pt, ru, zh, ar, he). Uno desconocido se responde en inglés.
    @Pattern(regexp = "[a-z]{2}", message = "Choose a supported language.")
    String language,
    // Última selección mostrada. Solo da contexto al modelo: los precios siempre se vuelven a cotizar.
    @Valid Selection selection
) {
    /** user escribe el huésped; assistant, la respuesta anterior del asistente. */
    public record Message(
        @NotBlank
        @Pattern(regexp = "user|assistant", message = "Unknown message role.")
        String role,
        @NotBlank(message = "Write a message.")
        @Size(max = 1000, message = "Messages can have at most 1000 characters.")
        String text
    ) { }

    public record Selection(
        @Min(1) Integer roomTypeId,
        LocalDate checkIn,
        LocalDate checkOut,
        @Min(1) Integer guests,
        List<Integer> serviceIds
    ) { }
}
