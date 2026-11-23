package com.example.demo.service;

import com.example.demo.dto.response.NotificationDTO;
import com.example.demo.dto.response.NotificationFeedDTO;
import com.example.demo.entities.Administrator;
import com.example.demo.entities.Client;
import com.example.demo.entities.Notification;
import com.example.demo.entities.Operator;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.User;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.entities.enums.NotificationType;
import com.example.demo.repository.NotificationRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.security.ResourceAccessService;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Guarda y entrega las notificaciones de cada cuenta. Los servicios de reservas, habitaciones
 * y suscripciones lo llaman dentro de su propia transacción, como la cola de correos: si la
 * operación se revierte, tampoco queda el aviso.
 */
@Service
@Transactional
public class NotificationService {
    // Avisos que genera el chat del personal. Se acumulan: uno por mensaje o corazón.
    private static final List<NotificationType> CHAT_TYPES = List.of(
        NotificationType.CHAT_MESSAGE,
        NotificationType.CHAT_PHOTO,
        NotificationType.CHAT_REACTION
    );
    private final NotificationRepository notifications;
    private final UserRepository users;
    private final TimeService time;
    private final ResourceAccessService access;

    public NotificationService(NotificationRepository notifications, UserRepository users, TimeService time,
            ResourceAccessService access) {
        this.notifications = notifications;
        this.users = users;
        this.time = time;
        this.access = access;
    }

    /** Aviso para la cuenta de un cliente. Una reserva sin cliente, por una cuenta borrada, no genera aviso. */
    public void notifyClient(Client client, Notification draft) {
        if (client == null || client.getUser() == null) {
            return;
        }
        save(client.getUser(), NotificationAudience.CLIENT, draft);
    }

    /**
     * Copia el aviso a cada cuenta del rol para que cada persona marque sus propias lecturas.
     * Quien ejecutó la acción no lo recibe: ya vio el resultado en su pantalla.
     */
    public void notifyRole(NotificationAudience audience, Notification draft) {
        Integer actor = access.actingUserId();
        for (User user : users.findByRoles_Name(audience.name())) {
            if (!user
                .getId()
                .equals(actor)) {
                save(user, audience, draft);
            }
        }
    }

    /** Aviso para el administrador a cargo de un operario, salvo que él mismo haya hecho el cambio. */
    public void notifyAdmin(Administrator admin, Notification draft) {
        if (admin == null || admin.getUser() == null || admin
            .getUser()
            .getId()
            .equals(access.actingUserId())) {
            return;
        }
        save(admin.getUser(), NotificationAudience.ADMIN, draft);
    }

    /** Aviso para un operario en el área de recepción, salvo que él mismo haya hecho el cambio. */
    public void notifyOperator(Operator operator, Notification draft) {
        if (operator == null || operator.getUser() == null || operator
            .getUser()
            .getId()
            .equals(access.actingUserId())) {
            return;
        }
        save(operator.getUser(), NotificationAudience.OPERATOR, draft);
    }

    /** Retira los avisos de una conversación del chat al abrirla: los mensajes ya están en pantalla. */
    public void markConversationRead(Integer userId, Integer operatorId) {
        notifications.markConversationRead(userId, operatorId, CHAT_TYPES, time.getCurrentDateTime());
    }

    /** Contador de pendientes y los 30 avisos más recientes del área. */
    @Transactional(readOnly = true)
    public NotificationFeedDTO feed(Integer userId, NotificationAudience audience) {
        List<NotificationDTO> recent = new ArrayList<>();
        for (Notification notification : notifications.findTop30ByUser_IdAndAudienceOrderByCreatedAtDescNotificationIdDesc(
            userId,
            audience
        )) {
            recent.add(NotificationDTO.fromNotification(notification));
        }
        return new NotificationFeedDTO(
            notifications.countByUser_IdAndAudienceAndReadAtIsNull(userId, audience),
            recent
        );
    }

    /** Marca un aviso propio como leído y devuelve el área actualizada. Uno ajeno responde como inexistente. */
    public NotificationFeedDTO markRead(Integer notificationId, Integer userId) {
        Notification notification = notifications
            .findByNotificationIdAndUser_Id(notificationId, userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found."));
        if (notification.getReadAt() == null) {
            notification.setReadAt(time.getCurrentDateTime());
        }
        // La consulta del área envía antes el cambio pendiente a la BD, así el contador ya lo incluye.
        return feed(userId, notification.getAudience());
    }

    public NotificationFeedDTO markAllRead(Integer userId, NotificationAudience audience) {
        notifications.markAllRead(userId, audience, time.getCurrentDateTime());
        return feed(userId, audience);
    }

    /** Identifica un cambio al correo actual aunque el cliente ya haya leído el aviso. */
    public boolean hasEmailChangeNotice(User user) {
        return notifications.existsByUser_IdAndTypeAndDetailIgnoreCase(
            user.getId(),
            NotificationType.EMAIL_CONFIRMATION_PENDING,
            user.getEmail()
        );
    }

    /** Retira los avisos de un tipo que ya no requieren acción, por ejemplo al confirmar el correo nuevo. */
    public void markTypeRead(User user, NotificationType type) {
        if (user != null) {
            notifications.markTypeRead(user.getId(), type, time.getCurrentDateTime());
        }
    }

    /** Nombre del huésped que mencionan los avisos del personal. Es null si la cuenta del cliente ya no existe. */
    public static String guestName(Reservation reservation) {
        return reservation.getClient() == null ? null : reservation
            .getClient()
            .getName() + " " + reservation
            .getClient()
            .getLastName();
    }

    // toBuilder copia los datos del borrador. Cada cuenta recibe su propia fila, sin lectura y con la hora del reloj.
    private void save(User user, NotificationAudience audience, Notification draft) {
        notifications.save(draft
            .toBuilder()
            .notificationId(null)
            .user(user)
            .audience(audience)
            .createdAt(time.getCurrentDateTime())
            .readAt(null)
            .build());
    }
}
