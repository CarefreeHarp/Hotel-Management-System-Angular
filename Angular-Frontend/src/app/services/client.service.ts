import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { ClientCreateRequestDTO, ClientUpdateRequestDTO } from '../models/dto/request/client-request-dto';
import { ClientDetailDTO } from '../models/dto/response/client-detail-dto';
import { ClientListDTO } from '../models/dto/response/client-list-dto';

type ClientResponseDTO = Omit<ClientDetailDTO, 'profilePhoto'> & { profilePhoto?: string | null };

// H2 devuelve null si falta la foto. El modelo de Angular omite esa propiedad.
function normalizeClient({ profilePhoto, ...client }: ClientResponseDTO): ClientDetailDTO {
  return profilePhoto ? {
    ...client,
    profilePhoto
  } : client;
}

@Injectable({ providedIn: 'root' })
export class ClientService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${BACKEND_ORIGIN}/clients`;

  // Filas de la tabla: sin foto ni contraseña.
  getAll(): Observable<ClientListDTO[]> {
    return this
      .http
      .get<ClientListDTO[]>(this.apiUrl);
  }

  getById(id: number): Observable<ClientDetailDTO> {
    return this
      .http
      .get<ClientResponseDTO>(`${this.apiUrl}/${id}`)
      .pipe(map(normalizeClient));
  }

  add(client: ClientCreateRequestDTO): Observable<void> {
    return this
      .http
      .post<void>(
      this.apiUrl,
      client
    );
  }

  // El backend conserva la contraseña guardada: el formulario de edición no la envía.
  update(
    id: number,
    client: ClientUpdateRequestDTO
  ): Observable<void> {
    return this
      .http
      .put<void>(
      `${this.apiUrl}/${id}`,
      client
    );
  }

  delete(id: number): Observable<void> {
    return this
      .http
      .delete<void>(`${this.apiUrl}/${id}`);
  }

}
