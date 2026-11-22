import { ReservationDTO } from './reservation-dto';
import { RoomTypeListDTO } from './room-type-list-dto';

// El conteo corresponde a fechas y huéspedes concretos. No es el inventario total del tipo.
export interface RoomTypeAvailabilityDTO {
  roomType: RoomTypeListDTO;
  availableRooms: number;
}

export interface BookingFloorRoomDTO {
  roomId: number;
  number: number;
  floor: number;
  roomTypeId: number;
  roomTypeName: string;
  nightlyPrice: number;
  capacity: number;
  areaSquareMeters: number;
  singleBeds: number;
  doubleBeds: number;
  bathrooms: number;
  tvInches?: number;
  heldByClient: boolean;
  availability: 'AVAILABLE' | 'INACTIVE' | 'OCCUPIED' | 'MAINTENANCE' | 'INSUFFICIENT_CAPACITY';
}

export interface QuoteRoomTypeDTO {
  name: string;
  nightlyPrice: number;
  mainPhoto: string
}

export interface QuoteServiceDTO {
  serviceId: number;
  name: string;
  price: number
}

export interface BookingQuoteDTO {
  roomType: QuoteRoomTypeDTO;
  checkInDate: string;
  checkOutDate: string;
  guestCount: number;
  nights: number;
  stayTotal: number;
  services: QuoteServiceDTO[];
  subtotal: number;
  total: number;
  discountApplied: boolean;
}

export interface ChargeDTO {
  itemId?: number;
  serviceId?: number;
  concept: string;
  quantity: number;
  unitPrice: number;
  subtotal: number;
  chargedAt?: string;
}

export interface PaymentViewDTO {
  paymentId: number;
  amount: number;
  paymentMethod: string;
  status: string;
  paidAt: string;
  operatorName: string;
}

export interface RefundViewDTO {
  refundId: number;
  amount: number;
  refundMethod: string;
  reason: string;
  status: string;
  notes: string;
  refundedAt: string;
  operatorName: string;
}

export interface ReservationDetailDTO {
  reservation: ReservationDTO;
  clientId?: number;
  roomFloor?: number;
  roomTypeMainPhoto?: string;
  maxCapacity?: number;
  createdAt: string;
  nightlyPrice: number;
  nights: number;
  folioId?: number;
  folioStatus?: string;
  issuedAt?: string;
  subtotal: number;
  total: number;
  discountApplied: boolean;
  // Pagado neto: pagos aprobados menos reembolsos aprobados.
  paidTotal: number;
  refundedTotal: number;
  balance: number;
  charges: ChargeDTO[];
  payments: PaymentViewDTO[];
  refunds: RefundViewDTO[];
  // Calificación de la estancia. Es null hasta que el cliente la envía después del check-out.
  rating?: RatingDTO | null;
}

// Estrellas de 1 a 5 y comentario opcional, como RatingDTO en el backend.
export interface RatingDTO {
  score: number;
  comment?: string;
  createdAt: string;
}
