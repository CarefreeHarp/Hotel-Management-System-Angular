import { ReservationStatus } from '../../enums/reservation-status';
import { RoomStatus } from '../../enums/room-status';

export interface StayDTO {
  reservationId: number;
  reservationCode: string;
  clientId?: number;
  guestName?: string;
  guestCount: number;
  checkInDate: string;
  checkOutDate: string;
  status: ReservationStatus;
  roomNumber?: number;
  roomTypeName?: string;
  roomStatus?: RoomStatus;
  // Total menos pagado neto, igual que el saldo del detalle de la reserva.
  balance: number;
}

export interface RoomToPrepareDTO {
  roomId: number;
  number: number;
  floor: number;
  roomTypeName: string;
  status: RoomStatus;
  // Hay una llegada asignada que todavía no hizo check-in.
  arrivalExpected: boolean;
}

export interface FrontDeskBoardDTO {
  date: string;
  arrivals: StayDTO[];
  inHouse: StayDTO[];
  departures: StayDTO[];
  rooms: RoomToPrepareDTO[];
}
