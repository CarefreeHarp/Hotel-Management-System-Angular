package com.example.demo.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * Respuesta de GET /chats/{operatorId}/messages. Al abrir la conversación trae los últimos mensajes;
 * en cada consulta de Angular, solo los nuevos y el estado de los que ya están en pantalla.
 *
 * @param hasOlder           hay mensajes anteriores a la página. Solo se informa al abrir o al pedir anteriores.
 * @param seenUpTo           último mensaje propio que el otro lado ya vio; los anteriores también están vistos.
 * @param heartedIds         mensajes con corazón desde since: el resto de los que están en pantalla no lo tienen.
 */
@JsonInclude(JsonInclude
    .Include
    .NON_NULL)
public record ChatThreadDTO(
    Integer operatorId,
    String operatorName,
    String adminName,
    List<ChatMessageDTO> messages,
    Boolean hasOlder,
    Integer seenUpTo,
    List<Integer> heartedIds
) {
}
