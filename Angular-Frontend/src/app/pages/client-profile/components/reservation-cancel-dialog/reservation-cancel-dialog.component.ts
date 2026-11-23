import { AfterViewInit, Component, ElementRef, Input, OnDestroy, Output, ViewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import { exhaustMap, Subject, timer } from 'rxjs';
import { ButtonComponent } from '../../../../components/button/button.component';
import { prefersReducedMotion } from '../../../../utils/motion';

// Duración del fundido de cierre definido en el SCSS del diálogo.
const CLOSE_DURATION = 90;

/** Confirma la cancelación con texto exacto. El diálogo nativo limita el foco y permite salir con Escape. */
@Component({
  selector: 'app-reservation-cancel-dialog',
  imports: [ButtonComponent, FormsModule, TranslocoPipe],
  templateUrl: './reservation-cancel-dialog.component.html',
  styleUrl: './reservation-cancel-dialog.component.scss',
})
export class ReservationCancelDialogComponent implements AfterViewInit, OnDestroy {
  @Input() reservationCode = '';
  // Las reservas conservan sus textos por defecto. El plan reutiliza la misma confirmación escrita.
  @Input() titleKey = 'profile.cancel.title';
  @Input() descriptionKey = 'profile.cancel.description';
  @Input() eyebrowKey = 'reservationHistory.clientTitle';
  @Input() keepKey = 'profile.cancel.keep';
  @Input() busy = false;
  @Input() errorMessage = '';
  @ViewChild('dialog') private dialog?: ElementRef<HTMLDialogElement>;
  private readonly confirmedSubject = new Subject<void>();
  private readonly dismissedSubject = new Subject<void>();
  private readonly closeSubject = new Subject<void>();
  @Output() readonly confirmed = this
    .confirmedSubject
    .asObservable();
  @Output() readonly dismissed = this
    .dismissedSubject
    .asObservable();
  // La frase cambia con el idioma. se traduce al crear el diálogo.
  readonly confirmationPhrase = translate('profile.cancel.phrase');
  confirmationText = '';

  constructor() {
    // El perfil retira el diálogo al recibir dismissed: se avisa cuando termina el fundido de cierre.
    // exhaustMap ignora un segundo Escape o clic mientras el diálogo se desvanece.
    this
      .closeSubject
      .pipe(
      exhaustMap(() => {
        this
          .dialog
          ?.nativeElement
          .close();
        return timer(prefersReducedMotion() ? 0 : CLOSE_DURATION);
      }),
      takeUntilDestroyed(),
    )
      .subscribe(() => this
        .dismissedSubject
        .next());
  }

  ngAfterViewInit(): void {
    this
      .dialog
      ?.nativeElement
      .showModal();
  }

  confirmCancellation(): void {
    // También comprueba los envíos con Enter. No acepta espacios extra ni cambios de mayúsculas.
    if (this.busy || this.confirmationText !== this.confirmationPhrase) {
      return;
    }
    this
      .confirmedSubject
      .next();
  }

  dismiss(event?: Event): void {
    event?.preventDefault();
    if (this.busy) {
      return;
    }
    this
      .closeSubject
      .next();
  }

  ngOnDestroy(): void {
    // Cerrar antes de retirar el diálogo permite que el navegador restituya el foco.
    this
      .dialog
      ?.nativeElement
      .close();
    this
      .confirmedSubject
      .complete();
    this
      .dismissedSubject
      .complete();
  }
}
