import { BACKEND_ORIGIN } from '../config/backend-origin';
import { DOCUMENT } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import {
  catchError, distinctUntilChanged, EMPTY, exhaustMap, filter, fromEvent, map, merge, Observable, pairwise,
  ReplaySubject, share, startWith, Subject, switchMap, tap, timer,
} from 'rxjs';
import { NotificationAudience, NotificationDTO, NotificationFeedDTO } from '../models/dto/response/notification-response-dto';

// Cada 3 s con la pestaña visible: los avisos emergentes llegan casi al momento. La consulta es liviana.
const POLL_INTERVAL = 3000;

/**
 * Avisos de la cuenta autenticada. La identidad viaja en el JWT del interceptor; la petición solo
 * indica el área. La campana y los tableros comparten una sola consulta por área.
 */
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly http = inject(HttpClient);
  private readonly document = inject(DOCUMENT);
  private readonly api = `${BACKEND_ORIGIN}/notifications`;
  /**
   * Turnos de consulta: uno inmediato y luego cada 3 s mientras la pestaña está visible. Oculta
   * (minimizada o detrás de otra pestaña) no consulta; al volver consulta en el acto.
   */
  private readonly ticks = fromEvent(this.document, 'visibilitychange').pipe(
    map(() => this.document.visibilityState === 'visible'),
    startWith(this.document.visibilityState === 'visible'),
    distinctUntilChanged(),
    switchMap((visible) => visible ? timer(0, POLL_INTERVAL) : EMPTY),
  );
  // Las respuestas de marcar como leídas actualizan el área sin esperar la siguiente consulta.
  private readonly updates = new Subject<{ audience: NotificationAudience; feed: NotificationFeedDTO }>();
  private readonly feeds = new Map<NotificationAudience, Observable<NotificationFeedDTO>>();

  /**
   * Área compartida: la consulta empieza al suscribirse y sigue los turnos de ticks. exhaustMap omite
   * un turno si la lectura anterior no terminó. Sin suscriptores la consulta se detiene y la última
   * respuesta se descarta: otra sesión en el mismo navegador nunca ve avisos de la anterior.
   */
  feed(audience: NotificationAudience): Observable<NotificationFeedDTO> {
    let feed = this.feeds.get(audience);
    if (!feed) {
      feed = merge(
        this.ticks.pipe(
          exhaustMap(() => this
            .http
            .get<NotificationFeedDTO>(this.api, { params: { audience } })
            // Un fallo temporal conserva la última lista. La siguiente consulta lo reintenta.
            .pipe(catchError(() => EMPTY))),
        ),
        this
          .updates
          .pipe(
          filter((update) => update.audience === audience),
          map((update) => update.feed),
        ),
      ).pipe(share({
        connector: () => new ReplaySubject<NotificationFeedDTO>(1),
        resetOnRefCountZero: true,
      }));
      this
        .feeds
        .set(audience, feed);
    }
    return feed;
  }

  /** Avisos que no estaban en la lectura anterior. Los tableros los usan para recargarse solos. */
  arrivals(audience: NotificationAudience): Observable<NotificationDTO[]> {
    return this
      .feed(audience)
      .pipe(
      map((feed) => feed.notifications),
      // pairwise entrega la lectura anterior junto con la actual a partir de la segunda respuesta.
      pairwise(),
      map(([previous, current]) => {
        const known = new Set(previous.map((notification) => notification.notificationId));
        return current.filter((notification) => !known.has(notification.notificationId));
      }),
      filter((added) => added.length > 0),
    );
  }

  markRead(notification: NotificationDTO): Observable<NotificationFeedDTO> {
    return this
      .http
      .put<NotificationFeedDTO>(`${this.api}/${notification.notificationId}/read`, null)
      .pipe(tap((feed) => this
        .updates
        .next({ audience: notification.audience, feed })));
  }

  markAllRead(audience: NotificationAudience): Observable<NotificationFeedDTO> {
    return this
      .http
      .put<NotificationFeedDTO>(`${this.api}/read-all`, null, { params: { audience } })
      .pipe(tap((feed) => this
        .updates
        .next({ audience, feed })));
  }
}
