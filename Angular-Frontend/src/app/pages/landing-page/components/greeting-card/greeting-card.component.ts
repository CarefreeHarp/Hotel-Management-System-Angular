import { Component, ElementRef, inject, ViewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoPipe } from '@jsverse/transloco';
import { combineLatest, distinctUntilChanged, exhaustMap, filter, map, Subject, switchMap, timer } from 'rxjs';
import { DecorationMotif } from '../../../../models/dto/response/decoration-response-dto';
import { DecorationService } from '../../../../services/decoration.service';
import { SessionService } from '../../../../services/session.service';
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
  private readonly session = inject(SessionService);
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
    combineLatest([this.decorations.decoration$, this.session.profile$])
      .pipe(
        filter(([decoration]) => decoration.motif !== undefined),
        map(([decoration, profile]): GreetingCard => ({
          motif: decoration.motif!,
          // FSI…PDI aíslan el nombre: un nombre latino dentro de un texto árabe o hebreo no desordena la puntuación.
          name: profile?.name ? `\u2068${profile.name}\u2069` : undefined,
          key: `${decoration.date}|${decoration.motif}|${profile?.name ?? ''}`,
          keys: {
            title: `greetings.${decoration.motif}.title`,
            titleNamed: `greetings.${decoration.motif}.titleNamed`,
            message: `greetings.${decoration.motif}.message`,
          },
        })),
        distinctUntilChanged((previous, current) => previous.key === current.key),
        // switchMap cancela la espera si cambia la celebración o se abandona la portada antes de tiempo.
        switchMap((card) => timer(prefersReducedMotion() ? 0 : ARRIVAL_DELAY).pipe(map(() => card))),
        // Solo se marca como entregada cuando de verdad se muestra.
        filter((card) => this.decorations.claimGreeting(card.key)),
        takeUntilDestroyed(),
      )
      .subscribe((card) => {
        this.closing = false;
        this.card = card;
      });

    // Primero se desvanece y después se retira del DOM. exhaustMap ignora clics repetidos.
    this
      .closeSubject
      .pipe(
        exhaustMap(() => {
          this.closing = true;
          return timer(prefersReducedMotion() ? 0 : CLOSE_DURATION);
        }),
        takeUntilDestroyed(),
      )
      .subscribe(() => {
        this.card = undefined;
        this.closing = false;
      });
  }

  ornamentSource(motif: DecorationMotif): string {
    return `/images/ornaments/${ORNAMENT_FILES[motif]}.svg`;
  }

  close(): void {
    this.closeSubject.next();
  }
}
