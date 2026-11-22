import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { RoomDetailDTO } from '../models/dto/response/room-detail-dto';
import { RoomListDTO } from '../models/dto/response/room-list-dto';
import { RoomRequestDTO } from '../models/dto/request/room-request-dto';

@Injectable({ providedIn: 'root' })
export class RoomService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${BACKEND_ORIGIN}/rooms`;
  // Filas de la tabla, activas e inactivas.
  getAll(): Observable<RoomListDTO[]> {
    return this
      .http
      .get<RoomListDTO[]>(this.apiUrl);
  }
  getById(id: number): Observable<RoomDetailDTO> {
    return this
      .http
      .get<RoomDetailDTO>(this.apiUrl + '/' + id);
  }
  update(
    id: number,
    room: RoomRequestDTO
  ): Observable<void> {
    return this
      .http
      .put<void>(
      this.apiUrl + '/' + id,
      room
    );
  }
  // PUT sin cuerpo: el backend solo cambia el estado de activación de la habitación.
  activate(id: number): Observable<void> {
    return this
      .http
      .put<void>(this.apiUrl + '/' + id + '/activate', null);
  }
  deactivate(id: number): Observable<void> {
    return this
      .http
      .put<void>(this.apiUrl + '/' + id + '/deactivate', null);
  }
  // Termina la limpieza o el mantenimiento. El backend decide si queda disponible u ocupada.
  markReady(id: number): Observable<void> {
    return this
      .http
      .put<void>(this.apiUrl + '/' + id + '/ready', null);
  }
}
