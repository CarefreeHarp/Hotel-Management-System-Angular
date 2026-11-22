import { ReservationDetailDTO } from './dto/response/booking-response-dto';
import { ApplicationTimeService } from '../services/application-time.service';
export type BookingStep =
  | 'dates'
  | 'room-types'
  | 'floor'
  | 'services'
  | 'checkout'
  | 'payment';
export interface BookingStay {
  checkIn: string;
  checkOut: string;
  guests: number;
}
// El borrador se puede reconstruir desde la URL. Los datos de tarjeta viajan por separado.
export interface BookingDraft extends BookingStay {
  roomTypeId: number;
  roomId?: number;
  automaticAssignment?: boolean;
  serviceIds: number[];
}

// El backend envía este nombre cuando el cliente pagó o pidió el reembolso sin un operario.
export const CLIENT_SELF_SERVICE = 'Client self-service';

export const MILLISECONDS_PER_DAY = 86_400_000;

// Límites de una reserva y del pago simulado: los mismos que BookingService en el backend.
export const MAX_NIGHTS = 90;
export const MAX_YEARS_AHEAD = 2;
// Ningún tipo de habitación admite más de 10 huéspedes (RoomType.maxCapacity).
export const MAX_GUESTS = 10;
export const MIN_PAYMENT = 100000;
export const MAX_PAYMENT = 99999999.99;
// Las mismas reglas se comprueban en el servidor antes de modificar o cobrar.
export function canModifyReservation(detail: ReservationDetailDTO): boolean {
  const reservation = detail.reservation;
  return reservation.roomTypeId !== undefined &&
    (reservation.status === 'CHECKED_IN' ||
      ((reservation.status === 'PENDING' || reservation.status === 'CONFIRMED') &&
        reservation.checkInDate >= localDate()));
}
// Un huésped alojado puede saldar su cuenta hasta el check-out, también el día de salida.
export function canPayReservation(detail: ReservationDetailDTO): boolean {
  const reservation = detail.reservation;
  const upcoming = (reservation.status === 'PENDING' || reservation.status === 'CONFIRMED') &&
    reservation.checkOutDate > localDate();
  return detail.balance > 0 && (reservation.status === 'CHECKED_IN' || upcoming);
}
// El calendario usa la fecha local. Convertirla a UTC podría desplazar el día.
export function localDate(date = ApplicationTimeService.now()): string {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}
export function addDays(value: string, days: number): string {
  // Se construye a mediodía para operar sobre el día local. setDate normaliza también los cambios de mes y año.
  const date = new Date(`${value}T12:00:00`);
  date.setDate(date.getDate() + days);
  return localDate(date);
}
// Última llegada que se puede reservar: hoy más dos años.
export function latestCheckIn(): string {
  const date = ApplicationTimeService.now();
  date.setFullYear(date.getFullYear() + MAX_YEARS_AHEAD);
  return localDate(date);
}
// Las fechas ISO sin hora se comparan como días completos, independientemente del horario local.
export function stayNights(checkIn: string, checkOut: string): number {
  return Math.round((Date.parse(checkOut) - Date.parse(checkIn)) / MILLISECONDS_PER_DAY);
}
export function validStay(stay: BookingStay): boolean {
  const validDate = (value: string): boolean => {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) {
      return false;
    }
    const date = new Date(`${value}T12:00:00`);
    // Date puede normalizar fechas imposibles. Comparar de vuelta con la entrada evita aceptar, por ejemplo, un 31 de febrero.
    return !Number.isNaN(date.getTime()) && localDate(date) === value;
  };
  return (
    validDate(stay.checkIn) &&
    validDate(stay.checkOut) &&
    stay.checkIn >= localDate() &&
    stay.checkIn <= latestCheckIn() &&
    stay.checkOut > stay.checkIn &&
    stayNights(stay.checkIn, stay.checkOut) <= MAX_NIGHTS &&
    Number.isSafeInteger(stay.guests) &&
    stay.guests > 0 &&
    stay.guests <= MAX_GUESTS
  );
}
