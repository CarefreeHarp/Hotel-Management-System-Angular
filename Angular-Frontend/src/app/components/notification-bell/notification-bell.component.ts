import { AsyncPipe, CurrencyPipe, DatePipe } from '@angular/common';
import { Component, ElementRef, Input, LOCALE_ID, ViewChild, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import {
  BehaviorSubject, catchError, distinctUntilChanged, EMPTY, exhaustMap, filter, finalize, from, mergeMap, NEVER,
  Observable, Subject, switchMap, take, takeUntil, timer,
} from 'rxjs';
import { NotificationAudience, NotificationDTO } from '../../models/dto/response/notification-response-dto';
import { NotificationType } from '../../models/enums/notification-type';
import { ChatService } from '../../services/chat.service';
import { NotificationService } from '../../services/notification.service';
import { prefersReducedMotion } from '../../utils/motion';
import { NotificationLink, notificationLink } from '../../utils/notification-link';

// Plazos de AtlanPlus+ con hora exacta. Las demás fechas son días de llegada, salida o renovación.
const DEADLINE_TYPES = new Set<NotificationType>([
  NotificationType.SUBSCRIPTION_PAYMENT_REJECTED,
  NotificationType.SUBSCRIPTION_LAST_DAY,
]);
// En los reembolsos el detalle es el motivo, que se muestra traducido.
const REFUND_TYPES = new Set<NotificationType>([NotificationType.REFUND_ISSUED, NotificationType.REFUND_RECORDED]);
// Tiempo en pantalla de cada aviso emergente. Se detiene mientras el cursor o el foco están sobre los avisos.
const TOAST_DURATION = 6000;
// Si llegan muchos a la vez solo se apilan los más recientes; todos siguen en el panel de la campana.
const MAX_TOASTS = 3;
// Duración del fundido de cierre del panel, la misma del SCSS. Igual que los diálogos: 120 ms al abrir y 90 ms al cerrar.
const PANEL_CLOSE_DURATION = 90;

/**
 * Campana de la barra superior con el contador de pendientes y el panel de avisos del área.
 * Los textos se arman aquí con la traducción del tipo y los datos que guardó el backend.
 */
@Component({
  selector: 'app-notification-bell',
  imports: [AsyncPipe, DatePipe, RouterLink, TranslocoPipe],
  templateUrl: './notification-bell.component.html',
  styleUrl: './notification-bell.component.scss',
  host: {
    // Un clic fuera del panel o Escape lo cierran, como los menús de la barra.
    '(document:click)': 'closeOnOutsideClick($event)',
    '(document:keydown.escape)': 'closeOnEscape()',
  },
})
export class NotificationBellComponent {
  private readonly notifications = inject(NotificationService);
  private readonly chat = inject(ChatService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  // Los pipes formatean importes y fechas con el idioma elegido, igual que las plantillas.
  private readonly currency = new CurrencyPipe(inject(LOCALE_ID));
  private readonly dates = new DatePipe(inject(LOCALE_ID));
  private readonly audienceSubject = new BehaviorSubject<NotificationAudience | undefined>(undefined);
  private readonly markAllSubject = new Subject<void>();
  private readonly pausedSubject = new BehaviorSubject(false);
  private readonly dismissSubject = new Subject<number>();
  private readonly closePanelSubject = new Subject<void>();
  @ViewChild('bellButton') private bellButton?: ElementRef<HTMLButtonElement>;
  private currentAudience: NotificationAudience | undefined;
  open = false;
  // El panel sigue en pantalla mientras se desvanece; al terminar, open pasa a false y se retira.
  closing = false;
  busy = false;
  // Avisos emergentes visibles, el más reciente primero.
  toasts: NotificationDTO[] = [];

  @Input({ required: true }) set audience(value: NotificationAudience) {
    this.currentAudience = value;
    this
      .audienceSubject
      .next(value);
  }

  // La consulta periódica pertenece al servicio. switchMap cambia de área si cambia el rol de la barra.
  readonly feed$ = this
    .audienceSubject
    .pipe(
    distinctUntilChanged(),
    switchMap((audience) => audience === undefined ? EMPTY : this
      .notifications
      .feed(audience)),
  );

  constructor() {
    // exhaustMap ignora clics repetidos mientras termina la petición actual.
    this
      .markAllSubject
      .pipe(
      exhaustMap(() => {
        if (this.currentAudience === undefined) {
          return EMPTY;
        }
        this.busy = true;
        return this
          .notifications
          .markAllRead(this.currentAudience)
          .pipe(
          catchError(() => EMPTY),
          finalize(() => {
            this.busy = false;
          }),
        );
      }),
      takeUntilDestroyed(),
    )
      .subscribe();

    // arrivals ignora la primera lectura: al iniciar sesión no aparecen como emergentes los avisos antiguos.
    // Reutiliza la consulta periódica de la campana, sin pedir nada más al servidor.
    this
      .audienceSubject
      .pipe(
      distinctUntilChanged(),
      switchMap((audience) => audience === undefined ? EMPTY : this
        .notifications
        .arrivals(audience)),
      // La lista llega del más reciente al más antiguo. Se invierte para que el último quede arriba.
      mergeMap((added) => from(added
        .slice(0, MAX_TOASTS)
        .reverse())),
      mergeMap((notification) => this.showToast(notification)),
      takeUntilDestroyed(),
    )
      .subscribe();

    // exhaustMap ignora un segundo cierre (clic fuera, Escape) mientras el panel ya se desvanece.
    this
      .closePanelSubject
      .pipe(
      exhaustMap(() => {
        this.closing = true;
        return timer(prefersReducedMotion() ? 0 : PANEL_CLOSE_DURATION);
      }),
      takeUntilDestroyed(),
    )
      .subscribe(() => {
        this.open = false;
        this.closing = false;
      });
  }

  toggle(): void {
    if (this.open) {
      this.closePanel();
      return;
    }
    this.open = true;
    // El panel abierto ya muestra los avisos nuevos.
    this.dismissAll();
  }

  /** Abre la pantalla del aviso emergente y lo marca como leído, igual que desde el panel. */
  openToast(notification: NotificationDTO): void {
    this.dismiss(notification);
    this.read(notification);
  }

  dismiss(notification: NotificationDTO): void {
    this
      .dismissSubject
      .next(notification.notificationId);
  }

  // Leer o recorrer los avisos con el cursor o el teclado detiene su cierre automático.
  pauseToasts(paused: boolean): void {
    this
      .pausedSubject
      .next(paused);
  }

  /**
   * Muestra el aviso y lo retira a los seis segundos sin pausa, al cerrarlo o al abrir el panel.
   * Con la pausa activa el plazo se reinicia al soltarla, para dar tiempo a terminar de leer.
   */
  private showToast(notification: NotificationDTO): Observable<unknown> {
    // Un mensaje de la conversación abierta ya se ve en el chat, que además retira su aviso.
    if (this.open || this.chat.isOnScreen(notification)) {
      return EMPTY;
    }
    this.toasts = [notification, ...this
      .toasts
      .filter((toast) => toast.notificationId !== notification.notificationId)].slice(0, MAX_TOASTS);
    return this
      .pausedSubject
      .pipe(
      switchMap((paused) => paused ? NEVER : timer(TOAST_DURATION)),
      take(1),
      takeUntil(this
        .dismissSubject
        .pipe(filter((id) => id === notification.notificationId))),
      finalize(() => {
        this.toasts = this
          .toasts
          .filter((toast) => toast.notificationId !== notification.notificationId);
      }),
    );
  }

  private dismissAll(): void {
    for (const toast of this.toasts) {
      this.dismiss(toast);
    }
    this.pausedSubject.next(false);
  }

  markAllRead(): void {
    this
      .markAllSubject
      .next();
  }

  /**
   * Cierra el panel y marca el aviso. La petición no se cancela al navegar: HttpClient la completa
   * aunque la barra de la página anterior se destruya, y el servicio actualiza el contador.
   */
  read(notification: NotificationDTO): void {
    this.closePanel();
    if (!notification.read) {
      this
        .notifications
        .markRead(notification)
        .pipe(catchError(() => EMPTY))
        .subscribe();
    }
  }

  link(notification: NotificationDTO): NotificationLink {
    return notificationLink(notification);
  }

  // translate usa el idioma con el que arrancó la página, igual que el resto de textos armados en TS.
  message(notification: NotificationDTO): string {
    return translate(`notifications.messages.${notification.type}`, {
      code: notification.reservationCode ?? '',
      room: notification.roomNumber ?? '',
      name: notification.personName ?? '',
      amount: this.money(notification.amount),
      balance: this.money(notification.balance),
      date: notification.eventDate
        ? this
          .dates
          .transform(notification.eventDate, DEADLINE_TYPES.has(notification.type) ? 'medium' : 'mediumDate') ?? ''
        : '',
      detail: notification.detail && REFUND_TYPES.has(notification.type)
        ? translate(`enums.refundReason.${notification.detail}`)
        : notification.detail ?? '',
    });
  }

  closeOnOutsideClick(event: MouseEvent): void {
    if (this.open && event.target instanceof Node && !this
      .host
      .nativeElement
      .contains(event.target)) {
      this.closePanel();
    }
  }

  // Devuelve el foco a la campana para no perder la posición del teclado al cerrar.
  closeOnEscape(): void {
    if (!this.open && this.toasts.length > 0) {
      this.dismissAll();
      return;
    }
    if (this.open) {
      this.closePanel();
      this
        .bellButton
        ?.nativeElement
        .focus();
    }
  }

  private closePanel(): void {
    if (this.open) {
      this
        .closePanelSubject
        .next();
    }
  }

  private money(value?: number): string {
    return value === undefined ? '' : this
      .currency
      .transform(value, 'COP', 'symbol', '1.0-2') ?? '';
  }
}
