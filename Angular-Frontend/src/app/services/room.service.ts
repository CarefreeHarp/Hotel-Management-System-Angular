import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { translate } from '@jsverse/transloco';
import { Observable, concatMap, map } from 'rxjs';
import { RoomDetailDTO } from '../models/dto/response/room-detail-dto';
import { RoomListDTO } from '../models/dto/response/room-list-dto';
import { RoomRequestDTO } from '../models/dto/request/room-request-dto';

@Injectable({ providedIn: 'root' })
export class RoomService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/rooms';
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
  // El POST devuelve un cuerpo vacío. concatMap espera su respuesta antes de consultar el id para navegar.
  add(room: RoomRequestDTO): Observable<RoomListDTO> {
    return this
      .http
      .post<void>(
      this.apiUrl,
      room
    )
      .pipe(
      concatMap(() => this.getAll()),
      map((rooms) => {
        const created = rooms.find((item) => item.number === room.number);
        if (!created) {
          throw new Error(translate('api.createdNotFound'));
        }
        return created;
      }),
    );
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
