import { ReservationCreateRequestDTO } from './reservation-request-dto';

export interface RoomHoldRequestDTO {
  checkInDate: string;
  checkOutDate: string;
  guestCount: number;
  client: { clientId: number };
  room: ReservationCreateRequestDTO['room'];
}

export interface WompiBookingRequestDTO {
  stay: RoomHoldRequestDTO;
  services: { serviceId: number }[];
  amount: number;
}

export interface WompiSubscriptionRequestDTO {
  cardToken: string;
  acceptanceToken: string;
  personalDataToken: string;
  recurringAuthorized: boolean;
}
