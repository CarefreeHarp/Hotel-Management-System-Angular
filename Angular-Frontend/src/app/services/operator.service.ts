import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { OperatorDTO } from '../models/dto/response/operator-dto';
import { OperatorCreateRequestDTO, OperatorUpdateRequestDTO } from '../models/dto/request/operator-request-dto';

@Injectable({
  providedIn: 'root',
})
export class OperatorService {
  private readonly http = inject(HttpClient);
  // Recurso REST de OperatorController en Spring Boot.
  private readonly apiUrl = `${BACKEND_ORIGIN}/operators`;

  getAll(): Observable<OperatorDTO[]> {
    return this
      .http
      .get<OperatorDTO[]>(this.apiUrl);
  }

  // GET /operators?adminId=1 devuelve solo los operadores de ese administrador.
  getByAdministrator(adminId: number): Observable<OperatorDTO[]> {
    return this
      .http
      .get<OperatorDTO[]>(this.apiUrl, { params: { adminId } });
  }

  getById(id: number): Observable<OperatorDTO> {
    return this
      .http
      .get<OperatorDTO>(`${this.apiUrl}/${id}`);
  }

  // El backend solo lee admin.adminId y asigna el administrador registrado.
  add(operator: OperatorCreateRequestDTO): Observable<void> {
    return this
      .http
      .post<void>(
      this.apiUrl,
      operator
    );
  }

  // El backend conserva la contraseña guardada: solo se usa al crear.
  update(
    id: number,
    operator: OperatorUpdateRequestDTO
  ): Observable<void> {
    return this
      .http
      .put<void>(
      `${this.apiUrl}/${id}`,
      operator
    );
  }

  delete(id: number): Observable<void> {
    return this
      .http
      .delete<void>(`${this.apiUrl}/${id}`);
  }

}
