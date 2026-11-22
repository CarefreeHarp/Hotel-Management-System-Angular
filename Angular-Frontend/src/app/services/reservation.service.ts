import { ReservationCreateRequestDTO, ReservationStaffUpdateRequestDTO, ReservationClientUpdateRequestDTO, CashPaymentRequestDTO } from '../models/dto/request/reservation-request-dto';
import { CardPaymentRequestDTO } from '../models/dto/request/card-payment-request-dto';
import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { BookingFloorRoomDTO, BookingQuoteDTO, ReservationDetailDTO, RoomTypeAvailabilityDTO } from '../models/dto/response/booking-response-dto';
import { BookingDraft, BookingStay } from '../models/booking';
import { ReservationDTO } from '../models/dto/response/reservation-dto';
import { ReservationStatus } from '../models/enums/reservation-status';

export interface ReservationUpdate extends BookingDraft {
  status: ReservationStatus;
}

@Injectable({ providedIn: 'root' })
export class ReservationService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/reservations';

  downloadPdf(id: number): Observable<Blob> {
    return this.http.get(
      `${this.apiUrl}/${id}/pdf`,
      { responseType: 'blob' },
    );
  }

  getAll(): Observable<ReservationDTO[]> {
    return this
      .http
      .get<ReservationDTO[]>(this.apiUrl);
  }

  getByClientId(clientId: number): Observable<ReservationDTO[]> {
    return this
      .http
      .get<ReservationDTO[]>(this.apiUrl, {
      params: { clientId },
    });
  }

  getById(id: number): Observable<ReservationDTO> {
    return this
      .http
      .get<ReservationDTO>(`${this.apiUrl}/${id}`);
  }
  available(stay: BookingStay): Observable<RoomTypeAvailabilityDTO[]> {
    return this
      .http
      .get<RoomTypeAvailabilityDTO[]>(
      `${this.apiUrl}/available-room-types`,
      { params: { ...stay } },
    );
  }
  floorRooms(stay: BookingStay): Observable<BookingFloorRoomDTO[]> {
    return this
      .http
      .get<BookingFloorRoomDTO[]>(
        `${this.apiUrl}/floor-rooms`,
        { params: { ...stay } },
      );
  }
  quote(
    draft: BookingDraft,
    clientId?: number
  ): Observable<BookingQuoteDTO> {
    return this
      .http
      .get<BookingQuoteDTO>(
      `${this.apiUrl}/quote`,
      {
        params: {
          checkIn: draft.checkIn,
          checkOut: draft.checkOut,
          guests: draft.guests,
          roomTypeId: draft.roomTypeId,
          ...(clientId === undefined ? {} : { clientId }),
          serviceIds: draft.serviceIds,
        },
      }
    );
  }
  // La API recibe relaciones con identificadores. Asigna la habitación y fija los precios en el backend.
  create(
    clientId: number,
    draft: BookingDraft,
    payment?: CardPaymentRequestDTO,
  ): Observable<ReservationDetailDTO> {
    const body: ReservationCreateRequestDTO = {
      client: { clientId },
      room: {
        roomType: { roomTypeId: draft.roomTypeId },
        ...(draft.roomId === undefined ? {} : { roomId: draft.roomId }),
        ...(draft.automaticAssignment ? { automaticAssignment: true } : {}),
      },
      checkInDate: draft.checkIn,
      checkOutDate: draft.checkOut,
      guestCount: draft.guests,
      services: draft
        .serviceIds
        .map((serviceId) => ({ serviceId })),
      ...(payment ? { initialPayment: payment } : {}),
    };
    return this
      .http
      .post<ReservationDetailDTO>(
      this.apiUrl,
      body,
    );
  }
  // La edición no reenvía pagos: solo cambia estancia, servicios y estado.
  update(
    id: number,
    draft: ReservationUpdate
  ): Observable<void> {
    const body: ReservationStaffUpdateRequestDTO = {
      checkInDate: draft.checkIn,
      checkOutDate: draft.checkOut,
      guestCount: draft.guests,
      room: { roomType: { roomTypeId: draft.roomTypeId } },
      services: draft
        .serviceIds
        .map((serviceId) => ({ serviceId })),
      status: draft.status,
    };
    return this
      .http
      .put<void>(
      `${this.apiUrl}/${id}`,
      body
    );
  }
  /** La edición del cliente no envía estado, precios ni tipo de habitación. */
  updateForClient(
    id: number,
    clientId: number,
    draft: BookingDraft
  ): Observable<void> {
    const body: ReservationClientUpdateRequestDTO = {
      checkInDate: draft.checkIn,
      checkOutDate: draft.checkOut,
      guestCount: draft.guests,
      services: draft
        .serviceIds
        .map((serviceId) => ({ serviceId })),
    };
    return this
      .http
      .put<void>(
      `${this.apiUrl}/${id}/client`,
      body,
      { params: { clientId } }
    );
  }
  addPayment(
    id: number,
    clientId: number,
    payment: CardPaymentRequestDTO
  ): Observable<ReservationDetailDTO> {
    return this
      .http
      .post<ReservationDetailDTO>(
      `${this.apiUrl}/${id}/payments`,
      payment,
      {
        params: { clientId },
      }
    );
  }
  /** El operador envía solo el importe. El backend registra CASH y su identificador. */
  addCashPayment(
    id: number,
    operatorId: number,
    amount: number
  ): Observable<ReservationDetailDTO> {
    const body: CashPaymentRequestDTO = { amount };
    return this
      .http
      .post<ReservationDetailDTO>(
      `${this.apiUrl}/${id}/cash-payments`,
      body,
      {
        params: { operatorId },
      }
    );
  }
  /** Cancela sin reenviar la estancia ni recalcular sus precios históricos. */
  cancel(id: number): Observable<void> {
    return this
      .http
      .put<void>(`${this.apiUrl}/${id}/cancel`, null);
  }
  /** El backend también marca la habitación como ocupada. */
  checkIn(id: number): Observable<void> {
    return this
      .http
      .put<void>(`${this.apiUrl}/${id}/check-in`, null);
  }
  /** Exige saldo cero y deja la habitación en limpieza. */
  checkOut(id: number): Observable<void> {
    return this
      .http
      .put<void>(`${this.apiUrl}/${id}/check-out`, null);
  }
  delete(id: number): Observable<void> {
    return this
      .http
      .delete<void>(`${this.apiUrl}/${id}`);
  }
  details(id: number): Observable<ReservationDetailDTO> {
    return this
      .http
      .get<ReservationDetailDTO>(`${this.apiUrl}/${id}/details`);
  }
  history(clientId: number): Observable<ReservationDetailDTO[]> {
    return this
      .http
      .get<ReservationDetailDTO[]>(
      `${this.apiUrl}/history`,
      {
        params: { clientId },
      }
    );
  }
}
