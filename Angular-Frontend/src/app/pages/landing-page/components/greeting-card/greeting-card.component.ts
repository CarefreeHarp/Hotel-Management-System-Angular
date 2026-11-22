import { Component, ElementRef, inject, ViewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoPipe } from '@jsverse/transloco';
import {
  concatMap,
  defer,
  distinctUntilChanged,
  EMPTY,
  from,
  map,
  Observable,
  Subject,
  switchMap,
  take,
  tap,
  timer,
} from 'rxjs';
import { DecorationMotif } from '../../../../models/dto/response/decoration-response-dto';
import { DecorationService } from '../../../../services/decoration.service';
import { prefersReducedMotion } from '../../../../utils/motion';

// Mismos nombres de archivo que los ornamentos de la portada y de los PDF.
const ORNAMENT_FILES: Record<DecorationMotif, string> = {
  BIRTHDAY: 'birthday',
  HALLOWEEN: 'halloween',
  CHRISTMAS: 'christmas',
  NEW_YEAR: 'new-year',
};
// Espera a que termine la entrada de la portada (logo 1,6 s y título 1,4 s) antes de entregar la tarjeta.
// Si el fondo oscuro de la tarjeta aparece a mitad de la animación del logo, este parece cortarse de golpe.
const ARRIVAL_DELAY = 2000;
const CLOSE_DURATION = 160;

interface GreetingCard {
  motif: DecorationMotif;
  // Nombre de pila de la cuenta. Sin sesión la tarjeta no lleva nombre.
  name: string | undefined;
  key: string;
  // Claves de traducción de la celebración: greetings.<MOTIVO>.title, titleNamed y message.
  keys: { title: string; titleNamed: string; message: string };
}

/**
 * Tarjeta de felicitación de la landing en cada celebración: cumpleaños de la cuenta, Halloween,
 * Navidad y Año Nuevo. Se entrega una vez por celebración, día y persona en cada visita a la aplicación.
 */
@Component({
  selector: 'app-greeting-card',
  imports: [TranslocoPipe],
  templateUrl: './greeting-card.component.html',
  styleUrl: './greeting-card.component.scss',
})
export class GreetingCardComponent {
  private readonly decorations = inject(DecorationService);
  private readonly closeSubject = new Subject<void>();
  card: GreetingCard | undefined;
  closing = false;

  // El dialog aparece con la tarjeta. showModal lo abre en la capa superior y lleva el foco al botón.
  @ViewChild('cardDialog') set dialog(element: ElementRef<HTMLDialogElement> | undefined) {
    if (element && !element.nativeElement.open) {
      element.nativeElement.showModal();
    }
  }

  constructor() {
    this
      .decorations
      .decoration$
      .pipe(
        map(({ date, motif: accountMotif, holiday, profile }): GreetingCard[] => {
          // El motivo personal va primero. Si coincide con la festividad, se entrega una sola tarjeta.
          const motifs = new Set(
            [accountMotif, holiday].filter((motif) => motif !== undefined),
          );
          // FSI y PDI aíslan el nombre para conservar la puntuación en árabe y hebreo.
          const name = profile?.name ? `\u2068${profile.name}\u2069` : undefined;
          const recipient = profile?.clientId ?? profile?.name ?? '';

          return Array.from(motifs, (motif) => ({
            motif,
            name,
            key: `${date}|${motif}|${recipient}`,
            keys: {
              title: `greetings.${motif}.title`,
              titleNamed: `greetings.${motif}.titleNamed`,
              message: `greetings.${motif}.message`,
            },
          }));
        }),
        distinctUntilChanged((previous, current) =>
          previous.length === current.length &&
          previous.every((card, index) => card.key === current[index]?.key),
        ),
        // Si cambia el día o la cuenta, se cancela la tanda anterior, incluido su temporizador de cierre.
        switchMap((cards) => {
          this.card = undefined;
          this.closing = false;
          if (cards.length === 0) {
            return EMPTY;
          }

          return timer(prefersReducedMotion() ? 0 : ARRIVAL_DELAY).pipe(
            switchMap(() => from(cards)),
            // concatMap espera el cierre completo de una tarjeta antes de entregar la siguiente.
            concatMap((card) => this.presentCard(card)),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe();
  }

  private presentCard(card: GreetingCard): Observable<number> {
    return defer(() => {
      // Se marca al mostrarla. Si se sale de la portada antes, la tarjeta sigue disponible.
      if (!this.decorations.claimGreeting(card.key)) {
        return EMPTY;
      }
      this.card = card;

      return this.closeSubject.pipe(
        // Solo el primer clic o Escape inicia el cierre de esta tarjeta.
        take(1),
        switchMap(() => {
          this.closing = true;
          return timer(prefersReducedMotion() ? 0 : CLOSE_DURATION);
        }),
        tap(() => {
          this.card = undefined;
          this.closing = false;
        }),
      );
    });
  }

  ornamentSource(motif: DecorationMotif): string {
    return `/images/ornaments/${ORNAMENT_FILES[motif]}.svg`;
  }

  close(): void {
    this.closeSubject.next();
  }
}
