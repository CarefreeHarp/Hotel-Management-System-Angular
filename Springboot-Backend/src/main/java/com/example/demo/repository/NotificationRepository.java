package com.example.demo.repository;

import com.example.demo.entities.Notification;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.entities.enums.NotificationType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Consultas de las notificaciones de cada cuenta y área. */
public interface NotificationRepository extends JpaRepository<Notification, Integer> {
    // Las 30 más recientes del área. El id desempata los avisos creados en el mismo instante del reloj.
    List<Notification> findTop30ByUser_IdAndAudienceOrderByCreatedAtDescNotificationIdDesc(
        Integer userId,
        NotificationAudience audience
    );

    long countByUser_IdAndAudienceAndReadAtIsNull(Integer userId, NotificationAudience audience);

    // Leer el aviso no confirma el cambio. La búsqueda también incluye los avisos ya leídos.
    boolean existsByUser_IdAndTypeAndDetailIgnoreCase(
        Integer userId,
        NotificationType type,
        String detail
    );

    // Una cuenta solo puede leer o marcar sus propias notificaciones.
    Optional<Notification> findByNotificationIdAndUser_Id(Integer notificationId, Integer userId);

    // Modifying ejecuta el UPDATE en la BD y devuelve las filas afectadas, sin cargar cada aviso.
    @Modifying
    @Query("""
            UPDATE Notification notification
            SET notification.readAt = :readAt
            WHERE notification.user.id = :userId
              AND notification.audience = :audience
              AND notification.readAt IS NULL
            """)
    int markAllRead(
        @Param("userId") Integer userId,
        @Param("audience") NotificationAudience audience,
        @Param("readAt") LocalDateTime readAt
    );

    // Retira un aviso que ya no requiere acción, por ejemplo al confirmar el correo nuevo.
    @Modifying
    @Query("""
            UPDATE Notification notification
            SET notification.readAt = :readAt
            WHERE notification.user.id = :userId
              AND notification.type = :type
              AND notification.readAt IS NULL
            """)
    int markTypeRead(
        @Param("userId") Integer userId,
        @Param("type") NotificationType type,
        @Param("readAt") LocalDateTime readAt
    );

    // Al abrir una conversación del chat se retiran sus avisos: los mensajes ya están en pantalla.
    @Modifying
    @Query("""
            UPDATE Notification notification
            SET notification.readAt = :readAt
            WHERE notification.user.id = :userId
              AND notification.operatorId = :operatorId
              AND notification.type IN :types
              AND notification.readAt IS NULL
            """)
    int markConversationRead(
        @Param("userId") Integer userId,
        @Param("operatorId") Integer operatorId,
        @Param("types") Collection<NotificationType> types,
        @Param("readAt") LocalDateTime readAt
    );
}
