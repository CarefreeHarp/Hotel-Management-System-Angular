package com.example.demo.dto.response;

import com.example.demo.entities.enums.ChatSender;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDateTime;

/**
 * Fila de la lista de chats. name es la otra persona: el operario para el administrador y el
 * administrador para el operario. Los campos last* faltan si la conversación aún no tiene mensajes.
 *
 * @param unread mensajes del otro lado que la cuenta todavía no ha visto.
 */
@JsonInclude(JsonInclude
    .Include
    .NON_NULL)
public record ChatConversationDTO(
    Integer operatorId,
    String name,
    String lastBody,
    Boolean lastPhoto,
    ChatSender lastSender,
    Boolean lastMine,
    LocalDateTime lastSentAt,
    long unread
) {
}
