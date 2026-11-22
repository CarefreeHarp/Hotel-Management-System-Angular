import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { RoomTypeDetailDTO } from '../models/dto/response/room-type-detail-dto';
import { RoomTypeListDTO } from '../models/dto/response/room-type-list-dto';
import { RoomTypeOptionDTO } from '../models/dto/response/room-type-option-dto';
import { RoomTypeRequestDTO } from '../models/dto/request/room-type-request-dto';

@Injectable({
  providedIn: 'root',
})
export class RoomTypeService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${BACKEND_ORIGIN}/room-types`;

  getAll(): Observable<RoomTypeListDTO[]> {
    return this
      .http
      .get<RoomTypeListDTO[]>(this.apiUrl);
  }

  // Solo id y nombre, para el selector del formulario de habitaciones.
  getOptions(): Observable<RoomTypeOptionDTO[]> {
    return this
      .http
      .get<RoomTypeOptionDTO[]>(`${this.apiUrl}/options`);
  }

  getById(id: number): Observable<RoomTypeDetailDTO> {
    return this
      .http
      .get<RoomTypeDetailDTO>(`${this.apiUrl}/${id}`);
  }

  update(
    id: number,
    roomType: RoomTypeRequestDTO
  ): Observable<void> {
    return this
      .http
      .put<void>(
      `${this.apiUrl}/${id}`,
      roomType
    );
  }
}
