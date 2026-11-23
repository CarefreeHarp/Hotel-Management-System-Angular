package com.example.demo.controller;

import com.example.demo.dto.response.ChatConversationDTO;
import com.example.demo.dto.response.ChatMessageDTO;
import com.example.demo.dto.response.ChatThreadDTO;
import com.example.demo.entities.enums.ChatSender;
import com.example.demo.security.ResourceAccessService;
import com.example.demo.service.ChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Chat entre un administrador y los operarios a su cargo. La conversación se identifica con el
 * operario. Cada método comprueba con el JWT que la cuenta sea ese operario o su administrador
 * actual; el lado del mensaje nunca llega en la petición. Angular consulta cada 2 segundos.
 */
@RestController
@RequestMapping("/chats")
public class ChatController {
    private final ChatService chats;
    private final ResourceAccessService access;

    public ChatController(ChatService chats, ResourceAccessService access) {
        this.chats = chats;
        this.access = access;
    }

    @GetMapping
    @Operation(
        summary = "Listar conversaciones",
        description = "Administración: una por operario a su cargo, con el último mensaje y los pendientes. Recepción: la conversación con su administrador."
    )
    public List<ChatConversationDTO> readConversations() {
        ChatSender side = access.requireChatSide();
        return chats.conversations(access.currentUserId(), side);
    }

    @GetMapping("/{operatorId}/messages")
    @Operation(
        summary = "Leer mensajes",
        description = "Sin after devuelve los 50 últimos (o los 50 anteriores a before). Con after, solo los nuevos. since indica desde qué mensaje informar los corazones."
    )
    public ChatThreadDTO readMessages(
        @Parameter(description = "Operator ID that identifies the conversation", example = "1") @PathVariable Integer operatorId,
        @Parameter(description = "Return only messages newer than this ID", example = "4") @RequestParam(required = false) Integer after,
        @Parameter(description = "Return the page before this message ID", example = "51") @RequestParam(required = false) Integer before,
        @Parameter(description = "Oldest message ID on screen, to report hearts from there", example = "1") @RequestParam(required = false) Integer since
    ) {
        ChatSender side = access.requireChatParticipant(operatorId);
        return chats.thread(operatorId, access.currentUserId(), side, after, before, since);
    }

    @PostMapping("/{operatorId}/messages")
    @Operation(
        summary = "Enviar un mensaje",
        description = "Formulario multipart con body (hasta 1000 caracteres), photo (JPEG o PNG de hasta 2 MB) o ambos. Avisa al otro lado en la campanita."
    )
    public ChatMessageDTO sendMessage(
        @Parameter(description = "Operator ID that identifies the conversation", example = "1") @PathVariable Integer operatorId,
        @Parameter(description = "Message text", example = "The guests in 409 have arrived.") @RequestParam(required = false) String body,
        @Parameter(description = "JPEG or PNG photo up to 2 MB") @RequestParam(required = false) MultipartFile photo
    ) {
        ChatSender side = access.requireChatParticipant(operatorId);
        return chats.send(operatorId, access.currentUserId(), side, body, photo);
    }

    @PutMapping("/{operatorId}/read")
    @Operation(
        summary = "Marcar la conversación como vista",
        description = "Marca como vistos los mensajes del otro lado y retira de la campanita los avisos de esta conversación."
    )
    public void markRead(
        @Parameter(description = "Operator ID that identifies the conversation", example = "1") @PathVariable Integer operatorId
    ) {
        ChatSender side = access.requireChatParticipant(operatorId);
        chats.markRead(operatorId, access.currentUserId(), side);
    }

    @PutMapping("/{operatorId}/messages/{messageId}/heart")
    @Operation(summary = "Reaccionar con un corazón", description = "Solo quien recibió el mensaje. Avisa a quien lo escribió.")
    public ChatMessageDTO addHeart(
        @Parameter(description = "Operator ID that identifies the conversation", example = "1") @PathVariable Integer operatorId,
        @Parameter(description = "Generated message ID", example = "1") @PathVariable Integer messageId
    ) {
        ChatSender side = access.requireChatParticipant(operatorId);
        return chats.setHeart(operatorId, messageId, access.currentUserId(), side, true);
    }

    @DeleteMapping("/{operatorId}/messages/{messageId}/heart")
    @Operation(summary = "Quitar el corazón", description = "Solo quien recibió el mensaje. No genera aviso.")
    public ChatMessageDTO removeHeart(
        @Parameter(description = "Operator ID that identifies the conversation", example = "1") @PathVariable Integer operatorId,
        @Parameter(description = "Generated message ID", example = "1") @PathVariable Integer messageId
    ) {
        ChatSender side = access.requireChatParticipant(operatorId);
        return chats.setHeart(operatorId, messageId, access.currentUserId(), side, false);
    }

    @GetMapping("/{operatorId}/messages/{messageId}/photo")
    @Operation(summary = "Descargar la foto de un mensaje", description = "Devuelve la imagen. La foto de un mensaje no cambia, así que el navegador la conserva un día.")
    public ResponseEntity<byte[]> readPhoto(
        @Parameter(description = "Operator ID that identifies the conversation", example = "1") @PathVariable Integer operatorId,
        @Parameter(description = "Generated message ID", example = "1") @PathVariable Integer messageId
    ) {
        access.requireChatParticipant(operatorId);
        ChatService.PhotoFile photo = chats.photo(operatorId, messageId);
        return ResponseEntity
            .ok()
            .contentType(MediaType.parseMediaType(photo.contentType()))
            // private: solo el navegador de quien participa la guarda, nunca un proxy compartido.
            .cacheControl(CacheControl
                .maxAge(1, TimeUnit.DAYS)
                .cachePrivate())
            .body(photo.data());
    }
}
