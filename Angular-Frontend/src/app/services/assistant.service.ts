import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { AssistantChatRequestDTO } from '../models/dto/request/assistant-request-dto';
import { AssistantChatResponseDTO } from '../models/dto/response/assistant-response-dto';

/** Asistente de reservas (Gemini en el backend). Ruta pública: con sesión, el interceptor envía el JWT. */
@Injectable({ providedIn: 'root' })
export class AssistantService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${BACKEND_ORIGIN}/assistant`;

  chat(request: AssistantChatRequestDTO): Observable<AssistantChatResponseDTO> {
    return this
      .http
      .post<AssistantChatResponseDTO>(`${this.apiUrl}/chat`, request);
  }
}
