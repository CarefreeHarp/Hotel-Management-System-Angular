import { NotificationDTO } from '../models/dto/response/notification-response-dto';
import { NotificationType } from '../models/enums/notification-type';

export interface NotificationLink {
  path: (string | number)[];
  fragment?: string;
  // Texto del enlace en el aviso emergente: dice a dónde lleva, por ejemplo "Ver reserva".
  actionKey: string;
}

// Los avisos de AtlanPlus+ abren la página del plan, donde se paga el atraso o se ve el historial.
const SUBSCRIPTION_TYPES = new Set<NotificationType>([
  NotificationType.SUBSCRIPTION_STARTED,
  NotificationType.SUBSCRIPTION_RENEWAL_SOON,
  NotificationType.SUBSCRIPTION_RENEWED,
  NotificationType.SUBSCRIPTION_PAYMENT_REJECTED,
  NotificationType.SUBSCRIPTION_LAST_DAY,
  NotificationType.SUBSCRIPTION_EXPIRED,
  NotificationType.SUBSCRIPTION_CANCELLED,
]);
// Mensajes, fotos y corazones del chat del personal abren la conversación.
export const CHAT_NOTIFICATION_TYPES = new Set<NotificationType>([
  NotificationType.CHAT_MESSAGE,
  NotificationType.CHAT_PHOTO,
  NotificationType.CHAT_REACTION,
]);

/** Pantalla que abre cada aviso. El área decide si la reserva se ve como cliente, recepción o administración. */
export function notificationLink(notification: NotificationDTO): NotificationLink {
  switch (notification.audience) {
    case 'CLIENT':
      return clientLink(notification);
    case 'OPERATOR':
      return operatorLink(notification);
    case 'ADMIN':
      return adminLink(notification);
    default:
      // Janitors y laborers tienen una sola página con sus habitaciones.
      return { path: ['/worker'], actionKey: 'notifications.actions.rooms' };
  }
}

function clientLink(notification: NotificationDTO): NotificationLink {
  if (SUBSCRIPTION_TYPES.has(notification.type)) {
    return { path: ['/atlan-plus'], actionKey: 'notifications.actions.atlanPlus' };
  }
  // La calificación se envía desde la tarjeta de la estancia en el perfil.
  if (notification.type === NotificationType.CHECK_OUT_COMPLETED && notification.reservationId !== undefined) {
    return {
      path: ['/profile'],
      fragment: `reservation-card-${notification.reservationId}`,
      actionKey: 'notifications.actions.rate',
    };
  }
  // Una reserva eliminada ya no tiene detalle. El perfil muestra el resto del historial.
  if (notification.type === NotificationType.RESERVATION_DELETED_BY_HOTEL || notification.reservationId === undefined) {
    return { path: ['/profile'], actionKey: 'notifications.actions.profile' };
  }
  return { path: ['/reservation', notification.reservationId], actionKey: 'notifications.actions.reservation' };
}

function operatorLink(notification: NotificationDTO): NotificationLink {
  // El operario tiene una sola conversación: la de su administrador.
  if (CHAT_NOTIFICATION_TYPES.has(notification.type)) {
    return { path: ['/operator', 'messages'], actionKey: 'notifications.actions.chat' };
  }
  if (notification.type === NotificationType.ROOM_READY_FOR_ARRIVAL) {
    return { path: ['/operator'], fragment: 'arrivals', actionKey: 'notifications.actions.frontDesk' };
  }
  if (notification.type === NotificationType.ARRIVAL_ROOM_IN_MAINTENANCE) {
    return { path: ['/operator'], fragment: 'rooms', actionKey: 'notifications.actions.frontDesk' };
  }
  return notification.reservationId === undefined
    ? { path: ['/operator'], actionKey: 'notifications.actions.frontDesk' }
    : { path: ['/operator', 'reservations', notification.reservationId], actionKey: 'notifications.actions.reservation' };
}

function adminLink(notification: NotificationDTO): NotificationLink {
  // El administrador abre la conversación con el operario que escribió o reaccionó.
  if (CHAT_NOTIFICATION_TYPES.has(notification.type) && notification.operatorId !== undefined) {
    return { path: ['/admin', 'messages', notification.operatorId], actionKey: 'notifications.actions.chat' };
  }
  if (notification.type === NotificationType.OPERATOR_ASSIGNED && notification.operatorId !== undefined) {
    return { path: ['/admin', 'operators', notification.operatorId], actionKey: 'notifications.actions.operator' };
  }
  return notification.reservationId === undefined
    ? { path: ['/admin'], actionKey: 'notifications.actions.panel' }
    : { path: ['/admin', 'reservations', notification.reservationId], actionKey: 'notifications.actions.reservation' };
}
