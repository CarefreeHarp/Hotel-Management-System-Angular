import type { NotificationType } from '../../enums/notification-type';

// Área donde se muestra cada aviso. Coincide con el rol que lo recibe en el backend.
export type NotificationAudience = 'CLIENT' | 'OPERATOR' | 'JANITOR' | 'LABORER' | 'ADMIN';

// Datos de un aviso, como NotificationDTO en el backend. El texto se arma con la traducción del tipo.
export interface NotificationDTO {
  notificationId: number;
  type: NotificationType;
  audience: NotificationAudience;
  reservationId?: number;
  reservationCode?: string;
  operatorId?: number;
  roomNumber?: number;
  personName?: string;
  amount?: number;
  balance?: number;
  eventDate?: string;
  detail?: string;
  createdAt: string;
  read: boolean;
}

// Contador de pendientes del área y sus avisos más recientes, del más nuevo al más antiguo.
export interface NotificationFeedDTO {
  unread: number;
  notifications: NotificationDTO[];
}
