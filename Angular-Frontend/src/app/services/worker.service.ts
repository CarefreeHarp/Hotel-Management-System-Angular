import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { WorkerDTO } from '../models/dto/response/worker-dto';
import { WorkerCreateRequestDTO, WorkerUpdateRequestDTO } from '../models/dto/request/worker-request-dto';
import { RoomToPrepareDTO } from '../models/dto/response/front-desk-response-dto';

@Injectable({
  providedIn: 'root',
})
export class WorkerService {
  private readonly http = inject(HttpClient);
  // Recurso REST de WorkerController en Spring Boot.
  private readonly apiUrl = `${BACKEND_ORIGIN}/workers`;

  getAll(): Observable<WorkerDTO[]> {
    return this
      .http
      .get<WorkerDTO[]>(this.apiUrl);
  }

  getById(id: number): Observable<WorkerDTO> {
    return this
      .http
      .get<WorkerDTO>(`${this.apiUrl}/${id}`);
  }

  add(worker: WorkerCreateRequestDTO): Observable<void> {
    return this
      .http
      .post<void>(
      this.apiUrl,
      worker
    );
  }

  // El backend conserva la contraseña guardada: solo se usa al crear.
  update(
    id: number,
    worker: WorkerUpdateRequestDTO
  ): Observable<void> {
    return this
      .http
      .put<void>(
      `${this.apiUrl}/${id}`,
      worker
    );
  }

  delete(id: number): Observable<void> {
    return this
      .http
      .delete<void>(`${this.apiUrl}/${id}`);
  }

  // El backend decide qué habitaciones ve cada trabajador según su tipo:
  // limpieza para JANITOR y mantenimiento para LABORER.
  getRooms(id: number): Observable<RoomToPrepareDTO[]> {
    return this
      .http
      .get<RoomToPrepareDTO[]>(`${this.apiUrl}/${id}/rooms`);
  }

}
