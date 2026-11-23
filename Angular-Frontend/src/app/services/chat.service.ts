import { BACKEND_ORIGIN } from '../config/backend-origin';
import { DOCUMENT } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { ChatConversationDTO, ChatMessageDTO, ChatThreadDTO } from '../models/dto/response/chat-dto';
import { NotificationDTO } from '../models/dto/response/notification-response-dto';
import { CHAT_NOTIFICATION_TYPES } from '../utils/notification-link';
import { visibleTicks } from '../utils/visible-ticks';

// Cada 2 s con la pestaña visible: los mensajes llegan casi al momento. Solo viaja lo nuevo.
const POLL_INTERVAL = 2000;

export interface ChatThreadQuery {
  // Solo los mensajes posteriores a este id: la consulta periódica.
  after?: number;
  // La página anterior a este id: «Mensajes anteriores».
  before?: number;
  // Mensaje más antiguo en pantalla: desde ahí llegan los corazones.
  since?: number;
}

/**
 * Chat entre un administrador y los operarios a su cargo. La identidad y el lado de cada mensaje
 * salen del JWT; las peticiones solo indican la conversación, que se identifica con el operario.
 */
@Injectable({ providedIn: 'root' })
export class ChatService {
  private readonly http = inject(HttpClient);
  private readonly document = inject(DOCUMENT);
  private readonly api = `${BACKEND_ORIGIN}/chats`;
  // Conversación que la cuenta tiene abierta en pantalla. La campana no muestra emergentes de ella.
  private openOperatorId: number | undefined;

  /** Turnos de la consulta periódica de la lista y de la conversación abierta. */
  readonly ticks = visibleTicks(this.document, POLL_INTERVAL);

  conversations(): Observable<ChatConversationDTO[]> {
    return this
      .http
      .get<ChatConversationDTO[]>(this.api);
  }

  thread(operatorId: number, query: ChatThreadQuery = {}): Observable<ChatThreadDTO> {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(query)) {
      if (value !== undefined) {
        params = params.set(key, value);
      }
    }
    return this
      .http
      .get<ChatThreadDTO>(`${this.api}/${operatorId}/messages`, { params });
  }

  // FormData arma el formulario multipart con su separador; HttpClient no debe fijar el Content-Type.
  send(operatorId: number, body: string, photo?: Blob): Observable<ChatMessageDTO> {
    const form = new FormData();
    if (body) {
      form.append('body', body);
    }
    if (photo) {
      form.append('photo', photo, 'photo.jpg');
    }
    return this
      .http
      .post<ChatMessageDTO>(`${this.api}/${operatorId}/messages`, form);
  }

  markRead(operatorId: number): Observable<void> {
    return this
      .http
      .put<void>(`${this.api}/${operatorId}/read`, null);
  }

  setHeart(operatorId: number, messageId: number, hearted: boolean): Observable<ChatMessageDTO> {
    const url = `${this.api}/${operatorId}/messages/${messageId}/heart`;
    return hearted
      ? this.http.put<ChatMessageDTO>(url, null)
      : this.http.delete<ChatMessageDTO>(url);
  }

  // La foto exige el JWT, así que se descarga con HttpClient y se muestra como URL local del navegador.
  photo(operatorId: number, messageId: number): Observable<Blob> {
    return this
      .http
      .get(`${this.api}/${operatorId}/messages/${messageId}/photo`, { responseType: 'blob' });
  }

  setOpenConversation(operatorId: number | undefined): void {
    this.openOperatorId = operatorId;
  }

  /** Aviso del chat que está abierto y visible: sus mensajes ya están en pantalla. */
  isOnScreen(notification: NotificationDTO): boolean {
    return CHAT_NOTIFICATION_TYPES.has(notification.type)
      && notification.operatorId !== undefined
      && notification.operatorId === this.openOperatorId
      && this.document.visibilityState === 'visible';
  }
}
