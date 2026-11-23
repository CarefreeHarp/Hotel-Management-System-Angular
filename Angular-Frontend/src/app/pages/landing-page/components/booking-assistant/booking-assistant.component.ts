import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  DestroyRef,
  ElementRef,
  HostListener,
  Injector,
  OnDestroy,
  OnInit,
  ViewChild,
  afterNextRender,
  inject,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslocoPipe, TranslocoService, translate } from '@jsverse/transloco';
import { AssistantChatRequestDTO, AssistantMessageDTO } from '../../../../models/dto/request/assistant-request-dto';
import { AssistantSelectionDTO } from '../../../../models/dto/response/assistant-response-dto';
import { AssistantService } from '../../../../services/assistant.service';
import { SessionService } from '../../../../services/session.service';

// Mensajes recientes que se envían en cada turno (el servidor tampoco usa más) y largo máximo de cada uno.
const HISTORY = 12;
const MAX_TEXT = 1000;

/**
 * Asistente de reservas de la landing. El botón flotante aparece solo después de la portada y del video
 * del hotel, para no tapar esas secciones. La conversación vive en memoria; el precio y «Continuar
 * reserva» salen de la cotización real del servidor, y el huésped confirma y paga en /book-now.
 */
@Component({
  selector: 'app-booking-assistant',
  imports: [CurrencyPipe, DatePipe, ReactiveFormsModule, TranslocoPipe],
  templateUrl: './booking-assistant.component.html',
  styleUrl: './booking-assistant.component.scss',
})
export class BookingAssistantComponent implements OnInit, OnDestroy {
  @ViewChild('log') private log?: ElementRef<HTMLElement>;
  @ViewChild('input') private input?: ElementRef<HTMLTextAreaElement>;
  @ViewChild('fab') private fab?: ElementRef<HTMLButtonElement>;
  private readonly assistant = inject(AssistantService);
  private readonly session = inject(SessionService);
  private readonly router = inject(Router);
  private readonly transloco = inject(TranslocoService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly injector = inject(Injector);
  private observer: IntersectionObserver | undefined;

  visible = false;
  open = false;
  busy = false;
  error = '';
  messages: AssistantMessageDTO[] = [];
  selection: AssistantSelectionDTO | undefined;
  readonly draft = new FormControl('', { nonNullable: true, validators: [Validators.maxLength(500)] });
  readonly suggestions = [
    'assistant.suggestions.weekend',
    'assistant.suggestions.family',
    'assistant.suggestions.services',
  ];

  get signedInClient(): boolean {
    return this
      .session
      .clientId() !== undefined;
  }

  ngOnInit(): void {
    const video = document.querySelector('app-hotel-video');
    if (!video || typeof IntersectionObserver === 'undefined') {
      this.visible = true;
      return;
    }
    // Visible solo cuando el video ya quedó por encima de la pantalla: la portada y el video siguen limpios.
    this.observer = new IntersectionObserver(([entry]) => {
      this.visible = !!entry && !entry.isIntersecting && entry.boundingClientRect.bottom <= 0;
    });
    this
      .observer
      .observe(video);
  }

  ngOnDestroy(): void {
    this
      .observer
      ?.disconnect();
  }

  toggle(): void {
    if (this.open) {
      this.close();
      return;
    }
    this.open = true;
    this.afterRender(() => this
      .input
      ?.nativeElement
      .focus());
  }

  @HostListener('document:keydown.escape')
  close(): void {
    if (!this.open) {
      return;
    }
    this.open = false;
    // El foco vuelve al botón que abrió el panel.
    this.afterRender(() => this
      .fab
      ?.nativeElement
      .focus());
  }

  /** Enter envía; Shift+Enter agrega un salto de línea. */
  onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      this.send();
    }
  }

  sendSuggestion(key: string): void {
    this.send(translate(key));
  }

  send(text?: string): void {
    const value = (text ?? this.draft.value).trim();
    if (!value || this.busy || value.length > 500) {
      return;
    }
    this.error = '';
    this.messages = [...this.messages, { role: 'user', text: value }];
    this.draft.reset();
    this.busy = true;
    this.scrollLog();
    const selection = this.selection;
    const request: AssistantChatRequestDTO = {
      messages: this
        .messages
        .slice(-HISTORY)
        .map((message) => ({ ...message, text: message.text.slice(0, MAX_TEXT) })),
      language: this
        .transloco
        .getActiveLang(),
      ...(selection ? {
        selection: {
          roomTypeId: selection.roomTypeId,
          checkIn: selection.checkIn,
          checkOut: selection.checkOut,
          guests: selection.guests,
          serviceIds: selection.services.map((service) => service.serviceId),
        },
      } : {}),
    };
    this
      .assistant
      .chat(request)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (response) => {
          this.busy = false;
          this.messages = [
            ...this.messages,
            { role: 'assistant', text: response.reply || translate('assistant.emptyReply') },
          ];
          if (response.selection) {
            this.selection = response.selection;
          }
          this.scrollLog();
        },
        error: (error: unknown) => {
          // El mensaje vuelve al campo para reintentar sin escribirlo de nuevo.
          this.busy = false;
          this.messages = this
            .messages
            .slice(0, -1);
          this
            .draft
            .setValue(value);
          const status = error instanceof HttpErrorResponse ? error.status : 0;
          this.error = translate(status === 429 ? 'assistant.errors.tooMany'
            : status === 503 ? 'assistant.errors.unavailable' : 'assistant.errors.generic');
        },
      });
  }

  /**
   * Abre /book-now en el resumen con la selección en la URL; allí se vuelve a cotizar, se confirma y se paga.
   * Sin sesión, el guard lleva al acceso y, al terminar, devuelve a esta misma URL.
   */
  continueBooking(): void {
    const selection = this.selection;
    if (!selection) {
      return;
    }
    void this
      .router
      .navigate(['/book-now'], {
        queryParams: {
          step: 'checkout',
          'check-in': selection.checkIn,
          'check-out': selection.checkOut,
          guests: selection.guests,
          'room-type': selection.roomTypeId,
          'service-ids': selection.services.map((service) => service.serviceId),
        },
      });
  }

  private scrollLog(): void {
    this.afterRender(() => {
      const log = this.log?.nativeElement;
      if (log) {
        log.scrollTop = log.scrollHeight;
      }
    });
  }

  // Con eventCoalescing Angular dibuja en el siguiente cuadro: setTimeout podía llegar antes que el panel.
  private afterRender(action: () => void): void {
    afterNextRender(action, { injector: this.injector });
  }
}
