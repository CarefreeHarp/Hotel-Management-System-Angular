import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { AdministratorCreateRequestDTO, AdministratorUpdateRequestDTO } from '../models/dto/request/administrator-request-dto';
import { AdministratorDTO } from '../models/dto/response/administrator-dto';
import { AdministratorListDTO } from '../models/dto/response/administrator-list-dto';

@Injectable({
  providedIn: 'root',
})
export class AdministratorService {
  private readonly http = inject(HttpClient);
  // Recurso REST de AdministratorController en Spring Boot.
  private readonly apiUrl = `${BACKEND_ORIGIN}/administrators`;

  // Filas de la tabla, con cuántos operarios tiene cada uno.
  getAll(): Observable<AdministratorListDTO[]> {
    return this
      .http
      .get<AdministratorListDTO[]>(this.apiUrl);
  }

  // Id, nombre y correo, para el selector del formulario de operarios.
  getOptions(): Observable<AdministratorDTO[]> {
    return this
      .http
      .get<AdministratorDTO[]>(`${this.apiUrl}/options`);
  }

  getById(id: number): Observable<AdministratorDTO> {
    return this
      .http
      .get<AdministratorDTO>(`${this.apiUrl}/${id}`);
  }

  // El backend genera el id y responde sin cuerpo.
  add(administrator: AdministratorCreateRequestDTO): Observable<void> {
    return this
      .http
      .post<void>(
      this.apiUrl,
      administrator
    );
  }

  // El backend conserva la contraseña guardada: solo se usa al crear.
  update(
    id: number,
    administrator: AdministratorUpdateRequestDTO
  ): Observable<void> {
    return this
      .http
      .put<void>(
      `${this.apiUrl}/${id}`,
      administrator
    );
  }

  delete(id: number): Observable<void> {
    return this
      .http
      .delete<void>(`${this.apiUrl}/${id}`);
  }

}
