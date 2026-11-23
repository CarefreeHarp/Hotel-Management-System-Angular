package com.example.demo.entities.enums;

/**
 * Hechos que generan una notificación dentro de la web. El backend guarda el tipo y sus datos;
 * Angular elige el texto traducido con este valor. El comentario indica el identificador aprobado.
 */
public enum NotificationType {
    // Cliente: reservas.
    RESERVATION_PENDING, // C1
    RESERVATION_CONFIRMED, // C2
    PAYMENT_RECEIVED, // C3
    PAYMENT_REMINDER, // C4
    ARRIVAL_REMINDER, // C5
    RESERVATION_CHANGED_BY_HOTEL, // C6
    NEW_BALANCE_DUE, // C7
    REFUND_ISSUED, // C8
    RESERVATION_CANCELLED_BY_HOTEL, // C9
    RESERVATION_DELETED_BY_HOTEL, // C10
    CHECK_IN_COMPLETED, // C11
    DEPARTURE_TODAY, // C12
    CHECK_OUT_COMPLETED, // C13
    RESERVATION_NO_SHOW, // C14
    // Cliente: AtlanPlus+.
    SUBSCRIPTION_STARTED, // C15
    SUBSCRIPTION_RENEWAL_SOON, // C16
    SUBSCRIPTION_RENEWED, // C17
    SUBSCRIPTION_PAYMENT_REJECTED, // C18
    SUBSCRIPTION_LAST_DAY, // C19
    SUBSCRIPTION_EXPIRED, // C20
    SUBSCRIPTION_CANCELLED, // C21
    // Cliente: cuenta.
    EMAIL_CONFIRMATION_PENDING, // C24
    // Recepción.
    ROOM_READY_FOR_ARRIVAL, // O1
    ARRIVAL_ROOM_IN_MAINTENANCE, // O2
    CASH_REFUND_TO_DELIVER, // O3
    NEW_ARRIVAL_BOOKED, // O4
    ARRIVAL_CANCELLED, // O5
    IN_HOUSE_SERVICES_ADDED, // O7
    ARRIVAL_PENDING_PAYMENT, // O10
    // Janitor y laborer.
    ROOM_TO_CLEAN, // W1
    URGENT_CLEANING, // W2
    ROOM_TO_REPAIR, // W3
    URGENT_MAINTENANCE, // W4
    // Administración.
    CASH_PAYMENT_RECORDED, // A4
    REFUND_RECORDED, // A5
    OPERATOR_ASSIGNED, // A7
    // Chat entre administración y recepción. Lo recibe el otro lado de la conversación.
    CHAT_MESSAGE, // Mensaje de texto.
    CHAT_PHOTO, // Foto, con o sin pie.
    CHAT_REACTION // Corazón en un mensaje propio.
}
