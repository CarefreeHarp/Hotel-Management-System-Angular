package com.example.demo.service;

import com.example.demo.dto.response.ChatConversationDTO;
import com.example.demo.dto.response.ChatMessageDTO;
import com.example.demo.dto.response.ChatThreadDTO;
import com.example.demo.dto.response.OperatorDTO;
import com.example.demo.entities.Administrator;
import com.example.demo.entities.ChatMessage;
import com.example.demo.entities.ChatPhoto;
import com.example.demo.entities.Notification;
import com.example.demo.entities.Operator;
import com.example.demo.entities.enums.ChatSender;
import com.example.demo.entities.enums.NotificationType;
import com.example.demo.exception.FieldException;
import com.example.demo.repository.AdministratorRepository;
import com.example.demo.repository.ChatMessageRepository;
import com.example.demo.repository.ChatPhotoRepository;
import com.example.demo.repository.OperatorRepository;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * Chat entre un operario y el administrador a su cargo. La conversación se identifica con el
 * operario; el controlador ya comprobó que la cuenta participa y en qué lado. Cada mensaje, foto
 * o corazón deja un aviso en la campanita del otro lado, dentro de la misma transacción.
 */
@Service
@Transactional
public class ChatService {
    // Largo máximo del texto, igual que la columna body.
    private static final int MAX_BODY = 1000;
    // Texto del mensaje que se copia en el aviso de la campanita.
    private static final int PREVIEW_LENGTH = 120;
    // Lado mayor aceptado. Angular reduce las fotos a 1600 px antes de enviarlas.
    private static final int MAX_PHOTO_SIDE = 8000;
    // Formatos que Java lee sin bibliotecas adicionales. Angular convierte las demás fotos a JPEG.
    private static final Map<String, String> PHOTO_TYPES = Map.of(
        "jpeg", "image/jpeg",
        "png", "image/png"
    );

    private final ChatMessageRepository messages;
    private final ChatPhotoRepository photos;
    private final OperatorRepository operators;
    private final AdministratorRepository administrators;
    private final NotificationService notifications;
    private final TimeService time;

    public ChatService(
        ChatMessageRepository messages,
        ChatPhotoRepository photos,
        OperatorRepository operators,
        AdministratorRepository administrators,
        NotificationService notifications,
        TimeService time
    ) {
        this.messages = messages;
        this.photos = photos;
        this.operators = operators;
        this.administrators = administrators;
        this.notifications = notifications;
        this.time = time;
    }

    /** Foto lista para enviar al navegador. */
    public record PhotoFile(String contentType, byte[] data) { }

    /**
     * Lista de chats de la cuenta. Un administrador ve uno por operario a su cargo, aunque no haya
     * mensajes; primero los de actividad más reciente. Un operario ve solo el suyo.
     */
    @Transactional(readOnly = true)
    public List<ChatConversationDTO> conversations(Integer userId, ChatSender side) {
        if (side == ChatSender.OPERATOR) {
            Operator operator = operators
                .findByUser_Id(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Operator not found."));
            return summaries(Map.of(operator.getOperatorId(), operator
                .getAdmin()
                .getName()), side, userId);
        }
        Administrator admin = administrators
            .findByUser_Id(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Administrator not found."));
        List<OperatorDTO> team = operators.findAllForListByAdminId(admin.getAdminId());
        if (team.isEmpty()) {
            return List.of();
        }
        return summaries(team
            .stream()
            .collect(Collectors.toMap(
                OperatorDTO::getOperatorId,
                operator -> operator.getName() + " " + operator.getLastName()
            )),
            side, userId);
    }

    /**
     * Mensajes de una conversación. Sin after devuelve la última página (o la anterior a before)
     * e indica si hay más antiguos. Con after devuelve solo los nuevos. since es el mensaje más
     * antiguo que Angular tiene en pantalla: desde ahí se informan los corazones.
     */
    @Transactional(readOnly = true)
    public ChatThreadDTO thread(
        Integer operatorId,
        Integer userId,
        ChatSender side,
        Integer after,
        Integer before,
        Integer since
    ) {
        Operator operator = findOperator(operatorId);
        List<ChatMessage> page;
        Boolean hasOlder = null;
        if (after != null) {
            page = messages.findTop100ByOperator_OperatorIdAndChatMessageIdGreaterThanOrderByChatMessageIdAsc(
                operatorId,
                after
            );
        } else {
            page = new ArrayList<>(before == null
                ? messages.findTop50ByOperator_OperatorIdOrderByChatMessageIdDesc(operatorId)
                : messages.findTop50ByOperator_OperatorIdAndChatMessageIdLessThanOrderByChatMessageIdDesc(
                    operatorId,
                    before
                ));
            Collections.reverse(page);
            hasOlder = !page.isEmpty() && messages.existsByOperator_OperatorIdAndChatMessageIdLessThan(
                operatorId,
                page
                    .get(0)
                    .getChatMessageId()
            );
        }
        return new ChatThreadDTO(
            operatorId,
            fullName(operator),
            operator
                .getAdmin()
                .getName(),
            page
                .stream()
                .map(message -> ChatMessageDTO.fromMessage(message, userId))
                .toList(),
            hasOlder,
            messages.findLastReadId(operatorId, side),
            since == null ? null : messages.findHeartedIds(operatorId, since)
        );
    }

    /**
     * Guarda un mensaje con texto, foto o ambos y avisa al otro lado. El nombre de quien escribe se
     * copia en el mensaje para que el historial lo conserve si el operario cambia de administrador.
     */
    public ChatMessageDTO send(Integer operatorId, Integer userId, ChatSender side, String body, MultipartFile photo) {
        String text = body == null || body.isBlank() ? null : body.strip();
        if (text != null && text.length() > MAX_BODY) {
            throw new FieldException(HttpStatus.BAD_REQUEST, "body", "The message cannot exceed 1000 characters.");
        }
        PhotoUpload upload = photo == null || photo.isEmpty() ? null : readPhoto(photo);
        if (text == null && upload == null) {
            throw new FieldException(HttpStatus.BAD_REQUEST, "body", "Write a message or attach a photo.");
        }
        Operator operator = findOperator(operatorId);
        String senderName = side == ChatSender.ADMIN ? operator
            .getAdmin()
            .getName() : fullName(operator);
        ChatMessage message = messages.save(ChatMessage
            .builder()
            .operator(operator)
            .sender(side)
            .senderUserId(userId)
            .senderName(senderName)
            .body(text)
            .photoType(upload == null ? null : upload.contentType())
            .photoWidth(upload == null ? null : upload.width())
            .photoHeight(upload == null ? null : upload.height())
            .sentAt(time.getCurrentDateTime())
            .build());
        if (upload != null) {
            photos.save(ChatPhoto
                .builder()
                .message(message)
                .data(upload.data())
                .build());
        }
        notifyOtherSide(operator, side, Notification
            .builder()
            .type(upload == null ? NotificationType.CHAT_MESSAGE : NotificationType.CHAT_PHOTO)
            .operatorId(operatorId)
            .personName(senderName)
            .detail(preview(text))
            .build());
        return ChatMessageDTO.fromMessage(message, userId);
    }

    /**
     * Pone o quita el corazón del destinatario. Repetir la misma petición no cambia nada ni avisa
     * otra vez. Solo el corazón nuevo genera aviso; quitarlo no molesta a nadie.
     */
    public ChatMessageDTO setHeart(
        Integer operatorId,
        Integer messageId,
        Integer userId,
        ChatSender side,
        boolean hearted
    ) {
        ChatMessage message = messages
            .findByChatMessageIdAndOperator_OperatorId(messageId, operatorId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found."));
        if (message.getSender() == side) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only the recipient can react to a message.");
        }
        if (message.isHearted() != hearted) {
            message.setHearted(hearted);
            if (hearted) {
                Operator operator = message.getOperator();
                notifyOtherSide(operator, side, Notification
                    .builder()
                    .type(NotificationType.CHAT_REACTION)
                    .operatorId(operatorId)
                    .personName(side == ChatSender.ADMIN ? operator
                        .getAdmin()
                        .getName() : fullName(operator))
                    .detail(preview(message.getBody()))
                    .build());
            }
        }
        return ChatMessageDTO.fromMessage(message, userId);
    }

    /** Marca como vistos los mensajes del otro lado y retira sus avisos de la campanita de esta cuenta. */
    public void markRead(Integer operatorId, Integer userId, ChatSender side) {
        messages.markRead(operatorId, other(side), time.getCurrentDateTime());
        notifications.markConversationRead(userId, operatorId);
    }

    /** Bytes y tipo de la foto de un mensaje de la conversación. */
    @Transactional(readOnly = true)
    public PhotoFile photo(Integer operatorId, Integer messageId) {
        ChatPhoto photo = photos
            .findByChatMessageIdAndMessage_Operator_OperatorId(messageId, operatorId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found."));
        return new PhotoFile(photo
            .getMessage()
            .getPhotoType(), photo.getData());
    }

    // Una sola consulta para los últimos mensajes y otra para los pendientes, sin importar cuántos operarios haya.
    private List<ChatConversationDTO> summaries(Map<Integer, String> names, ChatSender side, Integer userId) {
        Map<Integer, ChatMessage> last = messages
            .findLastMessages(names.keySet())
            .stream()
            .collect(Collectors.toMap(message -> message
                .getOperator()
                .getOperatorId(), Function.identity()));
        Map<Integer, Long> unread = messages
            .findUnreadOperatorIds(names.keySet(), other(side))
            .stream()
            .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        return names
            .entrySet()
            .stream()
            .sorted(Comparator
                .comparing((Map.Entry<Integer, String> entry) -> last.containsKey(entry.getKey())
                    ? -last
                        .get(entry.getKey())
                        .getChatMessageId()
                    : Integer.MAX_VALUE)
                .thenComparing(Map.Entry::getValue))
            .map(entry -> {
                ChatMessage message = last.get(entry.getKey());
                return new ChatConversationDTO(
                    entry.getKey(),
                    entry.getValue(),
                    message == null ? null : message.getBody(),
                    message == null ? null : message.getPhotoType() != null,
                    message == null ? null : message.getSender(),
                    message == null ? null : userId.equals(message.getSenderUserId()),
                    message == null ? null : message.getSentAt(),
                    unread.getOrDefault(entry.getKey(), 0L)
                );
            })
            .toList();
    }

    private Operator findOperator(Integer operatorId) {
        return operators
            .findById(operatorId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Operator not found."));
    }

    // El administrador avisa a su operario; el operario, al administrador que lo tiene a cargo ahora.
    private void notifyOtherSide(Operator operator, ChatSender side, Notification draft) {
        if (side == ChatSender.ADMIN) {
            notifications.notifyOperator(operator, draft);
        } else {
            notifications.notifyAdmin(operator.getAdmin(), draft);
        }
    }

    private static ChatSender other(ChatSender side) {
        return side == ChatSender.ADMIN ? ChatSender.OPERATOR : ChatSender.ADMIN;
    }

    private static String fullName(Operator operator) {
        return operator.getName() + " " + operator.getLastName();
    }

    private static String preview(String text) {
        if (text == null || text.length() <= PREVIEW_LENGTH) {
            return text;
        }
        return text
            .substring(0, PREVIEW_LENGTH - 1)
            .strip() + "…";
    }

    private record PhotoUpload(String contentType, int width, int height, byte[] data) { }

    /**
     * Comprueba el contenido real del archivo, no su nombre ni el tipo que declara el navegador.
     * Solo lee la cabecera de la imagen para conocer formato y medidas, sin decodificarla completa.
     */
    private static PhotoUpload readPhoto(MultipartFile photo) {
        if (photo.getSize() > ChatPhoto.MAX_BYTES) {
            throw new FieldException(HttpStatus.BAD_REQUEST, "photo", "The photo cannot exceed 2 MB.");
        }
        FieldException invalid = new FieldException(HttpStatus.BAD_REQUEST, "photo", "Attach a JPEG or PNG image.");
        try {
            byte[] data = photo.getBytes();
            try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
                Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) {
                    throw invalid;
                }
                ImageReader reader = readers.next();
                try {
                    String contentType = PHOTO_TYPES.get(reader
                        .getFormatName()
                        .toLowerCase(Locale.ROOT));
                    if (contentType == null) {
                        throw invalid;
                    }
                    reader.setInput(input, true, true);
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);
                    if (width < 1 || height < 1 || width > MAX_PHOTO_SIDE || height > MAX_PHOTO_SIDE) {
                        throw invalid;
                    }
                    return new PhotoUpload(contentType, width, height, data);
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException exception) {
            throw invalid;
        }
    }
}
