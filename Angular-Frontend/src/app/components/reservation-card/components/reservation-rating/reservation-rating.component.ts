import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, Input, Output } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslocoPipe } from '@jsverse/transloco';
import { catchError, EMPTY, exhaustMap, finalize, Subject, tap } from 'rxjs';
import { RatingDTO, ReservationDetailDTO } from '../../../../models/dto/response/booking-response-dto';
import { ReservationService } from '../../../../services/reservation.service';
import { apiErrorMessage } from '../../../../utils/api-error';
import { ButtonComponent } from '../../../button/button.component';

/**
 * Calificación de una estancia terminada: la guardada en solo lectura o, para el cliente, el formulario de estrellas.
 * La tarjeta la carga por separado porque solo la necesitan las estancias terminadas.
 */
@Component({
  selector: 'app-reservation-rating',
  imports: [ButtonComponent, ReactiveFormsModule, TranslocoPipe],
  templateUrl: './reservation-rating.component.html',
  styleUrl: './reservation-rating.component.scss',
})
export class ReservationRatingComponent {
  private readonly reservations = inject(ReservationService);
  @Input({ required: true }) detail: ReservationDetailDTO | undefined;
  @Input() staff = false;
  private readonly ratedSubject = new Subject<RatingDTO>();
  @Output() readonly rated = this
    .ratedSubject
    .asObservable();
  private readonly submitSubject = new Subject<void>();
  readonly stars = [1, 2, 3, 4, 5];
  selectedRating = 0;
  // Comentario opcional con el mismo límite que valida el servidor.
  readonly comment = new FormControl('', {
    nonNullable: true,
    validators: [Validators.maxLength(500)],
  });
  // [formGroup] hace que Angular controle el envío: sin él, el navegador recarga la página al enviar.
  readonly form = new FormGroup({ comment: this.comment });
  savedRating: RatingDTO | undefined;
  busy = false;
  error = '';

  constructor() {
    // exhaustMap evita dos envíos si el cliente pulsa otra vez mientras se guarda.
    this
      .submitSubject
      .pipe(
      exhaustMap(() => this.save()),
      takeUntilDestroyed(),
    )
      .subscribe();
  }

  // La calificación persistida o la recién enviada. Con ella deja de pedir estrellas.
  get rating(): RatingDTO | undefined {
    return this
      .detail
      ?.rating ?? this.savedRating;
  }

  submit(): void {
    if (this.selectedRating > 0 && this
      .comment
      .valid) {
      this
        .submitSubject
        .next();
    }
  }

  private save() {
    const detail = this.detail;
    if (this.staff || !detail || detail.clientId === undefined || this.rating) {
      return EMPTY;
    }
    this.busy = true;
    this.error = '';
    const comment = this
      .comment
      .value
      .trim();
    return this
      .reservations
      .rate(detail.reservation.reservationId, detail.clientId, {
      score: this.selectedRating,
      ...(comment ? { comment } : {}),
    })
      .pipe(
      tap((rating) => {
        this.savedRating = rating;
        this
          .ratedSubject
          .next(rating);
      }),
      catchError((error: HttpErrorResponse) => {
        this.error = apiErrorMessage(error, 'reservationCard.ratingError');
        return EMPTY;
      }),
      finalize(() => {
        this.busy = false;
      }),
    );
  }
}
