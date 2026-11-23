package com.example.demo.dto.response;

import com.example.demo.entities.ChatMessage;
import com.example.demo.entities.enums.ChatSender;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDateTime;

/**
 * Mensaje del chat tal como lo muestra la conversación. mine indica si lo escribió la cuenta que
 * consulta; un administrador nuevo ve los mensajes de su antecesor del lado ADMIN pero no como propios.
 * La foto se descarga aparte con GET /chats/{operatorId}/messages/{messageId}/photo.
 */
@JsonInclude(JsonInclude
    .Include
    .NON_NULL)
public record ChatMessageDTO(
    Integer messageId,
    ChatSender sender,
    String senderName,
    boolean mine,
    String body,
    boolean photo,
    Integer photoWidth,
    Integer photoHeight,
    LocalDateTime sentAt,
    boolean hearted
) {
    public static ChatMessageDTO fromMessage(ChatMessage message, Integer viewerUserId) {
        return new ChatMessageDTO(
            message.getChatMessageId(),
            message.getSender(),
            message.getSenderName(),
            viewerUserId != null && viewerUserId.equals(message.getSenderUserId()),
            message.getBody(),
            message.getPhotoType() != null,
            message.getPhotoWidth(),
            message.getPhotoHeight(),
            message.getSentAt(),
            message.isHearted()
        );
    }
}
