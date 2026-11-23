package com.example.demo.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.example.demo.entities.Notification;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.entities.enums.NotificationType;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Datos de un aviso. Angular arma el texto traducido y el enlace a partir del tipo y del área. */
@JsonInclude(JsonInclude
    .Include
    .NON_NULL)
public record NotificationDTO(
    Integer notificationId,
    NotificationType type,
    NotificationAudience audience,
    Integer reservationId,
    String reservationCode,
    Integer operatorId,
    Integer roomNumber,
    String personName,
    BigDecimal amount,
    BigDecimal balance,
    LocalDateTime eventDate,
    String detail,
    LocalDateTime createdAt,
    boolean read
) {
    public static NotificationDTO fromNotification(Notification notification) {
        return new NotificationDTO(
            notification.getNotificationId(),
            notification.getType(),
            notification.getAudience(),
            notification.getReservationId(),
            notification.getReservationCode(),
            notification.getOperatorId(),
            notification.getRoomNumber(),
            notification.getPersonName(),
            notification.getAmount(),
            notification.getBalance(),
            notification.getEventDate(),
            notification.getDetail(),
            notification.getCreatedAt(),
            notification.getReadAt() != null
        );
    }
}
