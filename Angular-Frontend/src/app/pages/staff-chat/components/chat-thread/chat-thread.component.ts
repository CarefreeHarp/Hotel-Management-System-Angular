import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  DestroyRef,
  ElementRef,
  Injector,
  Input,
  OnDestroy,
  ViewChild,
  afterNextRender,
  inject,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TranslocoPipe, translate } from '@jsverse/transloco';
import {
  BehaviorSubject, EMPTY, Subject, catchError, concatMap, distinctUntilChanged, exhaustMap, finalize, from, mergeMap,
  switchMap, tap,
} from 'rxjs';
import { StaffAvatarComponent } from '../../../../components/staff-avatar/staff-avatar.component';
import { ChatMessageDTO, ChatSender, ChatThreadDTO } from '../../../../models/dto/response/chat-dto';
import { ChatService } from '../../../../services/chat.service';
import { apiFieldErrors } from '../../../../utils/api-error';
import { MAX_PHOTO_BYTES, downscalePhoto } from '../../../../utils/downscale-photo';

// Largo máximo del texto, igual que la columna del backend.
const MAX_TEXT = 1000;
// Distancia al final de la conversación con la que un mensaje nuevo baja la vista sola.
const NEAR_BOTTOM = 96;
// Fotos que se descargan a la vez al abrir una conversación con muchas.
const PHOTO_DOWNLOADS = 3;

// Fila ya preparada para la plantilla: evita recalcular grupos y fechas en cada detección de cambios.
interface ChatRow {
  message: ChatMessageDTO;
  // Del lado de quien mira: la burbuja va a la derecha.
  own: boolean;
  // Primer mensaje de su día: lleva la fecha encima.
  day: boolean;
  // Primer mensaje seguido de la misma persona: separa un poco los grupos.
  groupStart: boolean;
  // Nombre sobre la burbuja cuando no se deduce de la cabecera, por ejemplo un administrador anterior.
  showName: boolean;
  // «Visto» o «Enviado», solo bajo el último mensaje propio.
  statusKey?: string;
}

interface PendingPhoto {
  blob: Blob;
  url: string;
  width: number;
  height: number;
}

/**
 * Conversación entre un operario y su administrador. Consulta lo nuevo cada 2 s con la pestaña
 * visible, marca como vistos los mensajes del otro lado al mostrarlos y envía texto, fotos y corazones.
 * Las fotos se descargan con el JWT y se muestran como URL locales que se liberan al salir.
 */
@Component({
  selector: 'app-chat-thread',
  imports: [DatePipe, ReactiveFormsModule, RouterLink, StaffAvatarComponent, TranslocoPipe],
  templateUrl: './chat-thread.component.html',
  styleUrl: './chat-thread.component.scss',
  host: {
    '(document:keydown.escape)': 'closeViewer()',
  },
})
export class ChatThreadComponent implements OnDestroy {
  @ViewChild('log') private log?: ElementRef<HTMLElement>;
  @ViewChild('input') private input?: ElementRef<HTMLTextAreaElement>;
  private readonly chat = inject(ChatService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly injector = inject(Injector);
  private readonly operatorIdSubject = new BehaviorSubject<number | undefined>(undefined);
  private readonly readSubject = new Subject<number>();
  private readonly photoSubject = new Subject<{ operatorId: number; messageId: number }>();
  private readonly requestedPhotos = new Set<number>();
  // Corazones enviados sin respuesta: una consulta ya en camino no los revierte en pantalla.
  private readonly pendingHearts = new Set<number>();
  private currentId: number | undefined;
  // Último id recibido de la consulta. No avanza con los mensajes propios: así no se salta uno que llegó a la vez.
  private cursor = 0;

  // Lado de quien mira. Decide qué burbujas son propias y a cuáles se puede poner corazón.
  @Input({ required: true }) side: ChatSender = 'ADMIN';
  // Enlace a la lista en pantallas estrechas. El operario no tiene lista.
  @Input() backLink: (string | number)[] | undefined;
  @Input({ required: true }) set operatorId(value: number) {
    this
      .operatorIdSubject
      .next(value);
  }

  operatorName = '';
  adminName = '';
  messages: ChatMessageDTO[] = [];
  rows: ChatRow[] = [];
  hasOlder = false;
  seenUpTo = 0;
  loading = true;
  loadingOlder = false;
  unavailable = false;
  sending = false;
  error = '';
  // URL local de cada foto descargada, por id de mensaje.
  photoUrls: Record<number, string> = {};
  pending: PendingPhoto | undefined;
  viewerUrl: string | undefined;
  readonly draft = new FormControl('', { nonNullable: true, validators: [Validators.maxLength(MAX_TEXT)] });

  // La otra persona de la conversación: su nombre va en la cabecera.
  get counterpartName(): string {
    return this.side === 'ADMIN' ? this.operatorName : this.adminName;
  }

  constructor() {
    // Cada conversación: primero la última página y luego, cada 2 s, solo lo nuevo. switchMap descarta la
    // consulta de la conversación anterior; exhaustMap omite un turno si la lectura previa no terminó.
    this
      .operatorIdSubject
      .pipe(
      distinctUntilChanged(),
      switchMap((operatorId) => {
        this.reset(operatorId);
        if (operatorId === undefined) {
          return EMPTY;
        }
        return this
          .chat
          .thread(operatorId)
          .pipe(
          tap((thread) => this.open(thread)),
          switchMap(() => this
            .chat
            .ticks
            .pipe(exhaustMap(() => {
            const since = this.messages[0]?.messageId;
            return this
              .chat
              .thread(operatorId, { after: this.cursor, ...(since === undefined ? {} : { since }) })
              .pipe(
              tap((update) => this.apply(update, since)),
              // Un fallo temporal conserva la conversación. El siguiente turno lo reintenta.
              catchError(() => EMPTY),
            );
          }))),
          // Solo llega aquí un fallo al abrir: la conversación no existe o ya no es de esta cuenta.
          catchError(() => {
            this.loading = false;
            this.unavailable = true;
            return EMPTY;
          }),
        );
      }),
      takeUntilDestroyed(),
    )
      .subscribe();

    // En orden: si llega otro mensaje mientras se marca el anterior, se vuelve a marcar después.
    this
      .readSubject
      .pipe(
      concatMap((operatorId) => this
        .chat
        .markRead(operatorId)
        .pipe(catchError(() => EMPTY))),
      takeUntilDestroyed(),
    )
      .subscribe();

    this
      .photoSubject
      .pipe(
      mergeMap(({ operatorId, messageId }) => this
        .chat
        .photo(operatorId, messageId)
        .pipe(
        tap((blob) => {
          // Si mientras tanto se abrió otra conversación, la foto ya no se muestra.
          if (operatorId === this.currentId) {
            this.photoUrls = { ...this.photoUrls, [messageId]: URL.createObjectURL(blob) };
          }
        }),
        catchError(() => EMPTY),
      ), PHOTO_DOWNLOADS),
      takeUntilDestroyed(),
    )
      .subscribe();
  }

  ngOnDestroy(): void {
    this
      .chat
      .setOpenConversation(undefined);
    this.releasePhotos();
    this.clearPending();
  }

  /** Enter envía; Shift+Enter agrega un salto de línea. */
  onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
      event.preventDefault();
      this.send();
    }
  }

  send(): void {
    const operatorId = this.currentId;
    const text = this
      .draft
      .value
      .trim();
    const photo = this.pending;
    if (operatorId === undefined || this.sending || this.unavailable || (!text && !photo) || text.length > MAX_TEXT) {
      return;
    }
    this.sending = true;
    this.error = '';
    this
      .chat
      .send(operatorId, text, photo?.blob)
      .pipe(
      finalize(() => {
        this.sending = false;
      }),
      takeUntilDestroyed(this.destroyRef),
    )
      .subscribe({
        next: (message) => {
          if (operatorId !== this.currentId) {
            return;
          }
          this
            .draft
            .reset();
          if (photo) {
            // La foto ya está en el navegador: se reutiliza su URL en lugar de descargarla otra vez.
            this.photoUrls = { ...this.photoUrls, [message.messageId]: photo.url };
            this
              .requestedPhotos
              .add(message.messageId);
            this.pending = undefined;
          }
          this.merge([message]);
          this.scrollToBottom();
          this.focusInput();
        },
        error: (error: unknown) => {
          const status = error instanceof HttpErrorResponse ? error.status : 0;
          this.error = translate(status === 413 ? 'staffChat.errors.photoTooLarge'
            : apiFieldErrors(error)['photo'] ? 'staffChat.errors.photoInvalid'
              : status === 403 || status === 404 ? 'staffChat.unavailable' : 'staffChat.errors.send');
        },
      });
  }

  /** Reduce la foto elegida y la deja lista sobre el campo de texto. */
  pickPhoto(input: HTMLInputElement): void {
    const file = input.files?.[0];
    // Vaciar el campo permite elegir de nuevo la misma foto después de quitarla.
    input.value = '';
    if (!file) {
      return;
    }
    this.error = '';
    from(downscalePhoto(file))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (photo) => {
          if (photo.blob.size > MAX_PHOTO_BYTES) {
            this.error = translate('staffChat.errors.photoTooLarge');
            return;
          }
          this.clearPending();
          this.pending = { ...photo, url: URL.createObjectURL(photo.blob) };
          this.focusInput();
        },
        error: () => {
          this.error = translate('staffChat.errors.photoRead');
        },
      });
  }

  removePending(): void {
    this.clearPending();
    this.focusInput();
  }

  loadOlder(): void {
    const operatorId = this.currentId;
    const first = this.messages[0]?.messageId;
    if (operatorId === undefined || first === undefined || this.loadingOlder) {
      return;
    }
    this.loadingOlder = true;
    const log = this.log?.nativeElement;
    const previousHeight = log?.scrollHeight ?? 0;
    this
      .chat
      .thread(operatorId, { before: first })
      .pipe(
      finalize(() => {
        this.loadingOlder = false;
      }),
      takeUntilDestroyed(this.destroyRef),
    )
      .subscribe({
        next: (page) => {
          if (operatorId !== this.currentId) {
            return;
          }
          this.hasOlder = page.hasOlder ?? false;
          this.merge(page.messages);
          // Conserva a la vista el mismo mensaje: los anteriores aparecen arriba sin mover la lectura.
          this.afterRender(() => {
            if (log) {
              log.scrollTop += log.scrollHeight - previousHeight;
            }
          });
        },
        error: () => {
          this.error = translate('staffChat.errors.load');
        },
      });
  }

  /** Solo quien recibió el mensaje pone o quita el corazón. La pantalla cambia antes de la respuesta. */
  toggleHeart(message: ChatMessageDTO): void {
    const operatorId = this.currentId;
    if (operatorId === undefined || message.sender === this.side || this
      .pendingHearts
      .has(message.messageId)) {
      return;
    }
    const hearted = !message.hearted;
    this
      .pendingHearts
      .add(message.messageId);
    this.setHearted(message.messageId, hearted);
    this
      .chat
      .setHeart(operatorId, message.messageId, hearted)
      .pipe(
      finalize(() => this
        .pendingHearts
        .delete(message.messageId)),
      takeUntilDestroyed(this.destroyRef),
    )
      .subscribe({
        error: () => this.setHearted(message.messageId, !hearted),
      });
  }

  // Doble clic sobre un mensaje recibido pone el corazón, como en las aplicaciones de mensajería.
  heartByDoubleClick(message: ChatMessageDTO): void {
    if (!message.hearted) {
      this.toggleHeart(message);
    }
  }

  viewPhoto(message: ChatMessageDTO): void {
    this.viewerUrl = this.photoUrls[message.messageId];
  }

  closeViewer(): void {
    this.viewerUrl = undefined;
  }

  // Espacio reservado antes de descargar la foto: la conversación no salta al terminar.
  photoRatio(message: ChatMessageDTO): string {
    return message.photoWidth && message.photoHeight ? `${message.photoWidth} / ${message.photoHeight}` : '4 / 3';
  }

  private reset(operatorId: number | undefined): void {
    this.currentId = operatorId;
    this
      .chat
      .setOpenConversation(operatorId);
    this.cursor = 0;
    this.operatorName = '';
    this.adminName = '';
    this.setMessages([]);
    this.hasOlder = false;
    this.seenUpTo = 0;
    this.loading = operatorId !== undefined;
    this.loadingOlder = false;
    this.unavailable = false;
    this.error = '';
    this.viewerUrl = undefined;
    this.releasePhotos();
    this
      .pendingHearts
      .clear();
  }

  private open(thread: ChatThreadDTO): void {
    this.loading = false;
    this.operatorName = thread.operatorName;
    this.adminName = thread.adminName;
    this.hasOlder = thread.hasOlder ?? false;
    this.seenUpTo = thread.seenUpTo ?? 0;
    this.cursor = thread.messages.at(-1)?.messageId ?? 0;
    this.merge(thread.messages);
    // Abrir la conversación marca lo recibido como visto y retira sus avisos de la campanita.
    this
      .readSubject
      .next(thread.operatorId);
    this.scrollToBottom();
    this.focusInput();
  }

  /** Agrega lo nuevo, actualiza el visto y los corazones desde since, y baja si se estaba leyendo el final. */
  private apply(update: ChatThreadDTO, since: number | undefined): void {
    // Los nombres cambian si el operario pasa a otro administrador con la conversación abierta.
    const namesChanged = update.operatorName !== this.operatorName || update.adminName !== this.adminName;
    this.operatorName = update.operatorName;
    this.adminName = update.adminName;
    const seenUpTo = Math.max(this.seenUpTo, update.seenUpTo ?? 0);
    const seenChanged = seenUpTo !== this.seenUpTo;
    this.seenUpTo = seenUpTo;
    this.cursor = Math.max(this.cursor, ...update.messages.map((message) => message.messageId));
    if (since !== undefined && update.heartedIds) {
      const hearted = new Set(update.heartedIds);
      const changed = this
        .messages
        .some((message) => message.messageId >= since && !this
          .pendingHearts
          .has(message.messageId) && message.hearted !== hearted.has(message.messageId));
      if (changed) {
        // Un corazón nuevo en un mensaje propio ya se ve aquí: su aviso se retira como el de un mensaje.
        const reacted = this
          .messages
          .some((message) => message.sender === this.side && !message.hearted && hearted.has(message.messageId));
        this.setMessages(this
          .messages
          .map((message) => message.messageId >= since && !this
            .pendingHearts
            .has(message.messageId)
            ? { ...message, hearted: hearted.has(message.messageId) }
            : message));
        if (reacted) {
          this
            .readSubject
            .next(update.operatorId);
        }
      }
    }
    const known = new Set(this
      .messages
      .map((message) => message.messageId));
    const added = update
      .messages
      .filter((message) => !known.has(message.messageId));
    if (added.length === 0) {
      // Sin mensajes nuevos solo se recalculan las filas si cambió el visto o un nombre.
      if (seenChanged || namesChanged) {
        this.setMessages(this.messages);
      }
      return;
    }
    const nearBottom = this.isNearBottom();
    this.merge(added);
    if (nearBottom || added.some((message) => message.sender === this.side)) {
      this.scrollToBottom();
    }
    if (added.some((message) => message.sender !== this.side)) {
      this
        .readSubject
        .next(update.operatorId);
    }
  }

  // Une mensajes sin repetir y en el orden del servidor (id), y pide sus fotos.
  private merge(incoming: ChatMessageDTO[]): void {
    const byId = new Map(this
      .messages
      .map((message) => [message.messageId, message]));
    for (const message of incoming) {
      byId.set(message.messageId, message);
    }
    this.setMessages([...byId.values()].sort((first, second) => first.messageId - second.messageId));
    const operatorId = this.currentId;
    if (operatorId === undefined) {
      return;
    }
    for (const message of incoming) {
      if (message.photo && !this
        .requestedPhotos
        .has(message.messageId)) {
        this
          .requestedPhotos
          .add(message.messageId);
        this
          .photoSubject
          .next({ operatorId, messageId: message.messageId });
      }
    }
  }

  private setHearted(messageId: number, hearted: boolean): void {
    this.setMessages(this
      .messages
      .map((message) => message.messageId === messageId ? { ...message, hearted } : message));
  }

  private setMessages(messages: ChatMessageDTO[]): void {
    this.messages = messages;
    // El proyecto compila para ES2022, sin findLast.
    const lastOwn = [...messages]
      .reverse()
      .find((message) => message.sender === this.side);
    this.rows = messages.map((message, index) => {
      const previous = messages[index - 1];
      const own = message.sender === this.side;
      const day = !previous || previous
        .sentAt
        .slice(0, 10) !== message
        .sentAt
        .slice(0, 10);
      const groupStart = day || !previous || previous.sender !== message.sender || previous.senderName !== message.senderName;
      return {
        message,
        own,
        day,
        groupStart,
        showName: groupStart && (own ? !message.mine : message.senderName !== this.counterpartName),
        ...(message === lastOwn ? { statusKey: message.messageId <= this.seenUpTo ? 'staffChat.seen' : 'staffChat.sent' } : {}),
      };
    });
  }

  private isNearBottom(): boolean {
    const log = this.log?.nativeElement;
    return !log || log.scrollHeight - log.scrollTop - log.clientHeight < NEAR_BOTTOM;
  }

  private scrollToBottom(): void {
    this.afterRender(() => {
      const log = this.log?.nativeElement;
      if (log) {
        log.scrollTop = log.scrollHeight;
      }
    });
  }

  private focusInput(): void {
    this.afterRender(() => this
      .input
      ?.nativeElement
      .focus({ preventScroll: true }));
  }

  private clearPending(): void {
    if (this.pending) {
      URL.revokeObjectURL(this.pending.url);
      this.pending = undefined;
    }
  }

  private releasePhotos(): void {
    for (const url of Object.values(this.photoUrls)) {
      URL.revokeObjectURL(url);
    }
    this.photoUrls = {};
    this
      .requestedPhotos
      .clear();
  }

  // Con eventCoalescing Angular dibuja en el siguiente cuadro: setTimeout podía llegar antes que la lista.
  private afterRender(action: () => void): void {
    afterNextRender(action, { injector: this.injector });
  }
}
