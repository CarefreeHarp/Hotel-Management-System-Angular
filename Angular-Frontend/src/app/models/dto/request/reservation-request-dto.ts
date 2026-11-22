import { CardPaymentRequestDTO } from './card-payment-request-dto';
import { ReservationStatus } from '../../enums/reservation-status';

// El cliente envía fechas, huéspedes y servicios. El servidor conserva tipo y estado.
export interface ReservationClientUpdateRequestDTO {
  checkInDate: string;
  checkOutDate: string;
  guestCount: number;
  services: { serviceId: number }[];
}

export interface ReservationStaffUpdateRequestDTO extends ReservationClientUpdateRequestDTO {
  room: { roomType: { roomTypeId: number } };
  status: ReservationStatus;
}

// Solo viajan identificadores. El servidor valida las referencias y asigna la habitación.
export interface ReservationCreateRequestDTO extends ReservationClientUpdateRequestDTO {
  client: { clientId: number };
  room: { roomType: { roomTypeId: number } };
  initialPayment?: CardPaymentRequestDTO;
}

export interface CashPaymentRequestDTO {
  amount: number;
}

// La reserva y la fecha las fija el servidor. El comentario es opcional.
export interface RatingRequestDTO {
  score: number;
  comment?: string;
}
