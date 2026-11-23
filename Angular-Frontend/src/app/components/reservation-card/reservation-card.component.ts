import { AtlanBenefitComponent } from '../atlan-benefit/atlan-benefit.component';
import { ApplicationTimeService } from '../../services/application-time.service';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, inject, Input, Output } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import { Subject } from 'rxjs';
import { OptimizedImageDirective } from '../../directives/optimized-image.directive';
import { RatingDTO, ReservationDetailDTO } from '../../models/dto/response/booking-response-dto';
import { canModifyReservation, MILLISECONDS_PER_DAY } from '../../models/booking';
import { basePath } from '../../utils/base-path';

import { ButtonComponent } from '../button/button.component';
// Import propio: Angular solo carga aparte la calificación si nada más comparte esta línea.
import { ReservationRatingComponent } from './components/reservation-rating/reservation-rating.component';

// Calificación guardada de una estancia. El perfil la usa para actualizar sus filtros sin otra consulta.
export interface ReservationRated {
  reservationId: number;
  rating: RatingDTO;
}

@Component({
  selector: 'app-reservation-card',
  imports: [AtlanBenefitComponent, CurrencyPipe, DatePipe, OptimizedImageDirective, ButtonComponent, ReservationRatingComponent, TranslocoPipe],
  templateUrl: './reservation-card.component.html',
  styleUrl: './reservation-card.component.scss',
})
export class ReservationCardComponent {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  @Input({ required: true }) detail: ReservationDetailDTO | undefined;
  @Input({ required: true }) guestName: string = '';
  @Input() staff = false;
  private readonly cancellationRequestedSubject = new Subject<number>();
  @Output() readonly cancellationRequested = this
    .cancellationRequestedSubject
    .asObservable();
  private readonly ratedSubject = new Subject<ReservationRated>();
  @Output() readonly rated = this
    .ratedSubject
    .asObservable();

  // Solo las estancias terminadas tienen calificación: el cliente la envía y el personal ve la que ya exista.
  get showsRating(): boolean {
    const detail = this.detail;
    return detail?.reservation.status === 'CHECKED_OUT' && (!this.staff || !!detail.rating);
  }

  // La calificación llega sin la reserva. La tarjeta la agrega para que el historial y el perfil sepan cuál cambió.
  forwardRating(rating: RatingDTO): void {
    if (this.detail) {
      this
        .ratedSubject
        .next({ reservationId: this
          .detail
          .reservation
          .reservationId, rating });
    }
  }

  /** Solicita confirmación al perfil. La tarjeta no modifica ni elimina la reserva. */
  requestCancellation(): void {
    if (!this.canCancel || !this.detail) {
      return;
    }
    this
      .cancellationRequestedSubject
      .next(this
      .detail
      .reservation
      .reservationId);
  }

  // Solo se cancela antes de la llegada. El servidor rechaza también las estancias alojadas o finalizadas.
  get canCancel(): boolean {
    const status = this.detail?.reservation.status;
    return !this.staff && (status === 'PENDING' || status === 'CONFIRMED');
  }

  get canModify(): boolean {
    return !this.staff && !!this.detail && canModifyReservation(this.detail);
  }
  modify(): void {
    if (!this.detail || !this.canModify) {
      return;
    }
    void this
      .router
      .navigate(['/reservation', this
      .detail
      .reservation
      .reservationId, 'edit']);
  }
  openDetails(event?: MouseEvent): void {
    if (!this.detail) {
      return;
    }
    if (event?.target instanceof Element && event
      .target
      .closest('button, a, form')) {
      // closest reconoce controles anidados. Su clic debe ejecutar la acción propia sin abrir también la tarjeta.
      // El formulario de calificación también queda fuera: escribir el comentario no debe navegar.
      return;
    }
    void this
      .router
      .navigate(
      this.staff
        ? [
          basePath(this.route),
          'reservations',
          this
            .detail
            .reservation
            .reservationId,
        ]
        : ['/reservation', this
          .detail
          .reservation
          .reservationId],
      {
        queryParams: this.staff
          ? { clientId: this
            .detail
            .clientId }
          : {},
      },
    );
  }
  get otherGuests(): number {
    return Math.max(0, (this
      .detail
      ?.reservation
      .guestCount ?? 1) - 1);
  }
  get services(): string {
    return (
      this
        .detail
        ?.charges
        .map((charge) => charge.concept)
        .join(', ') ?? ''
    );
  }
  get servicesPreview(): string {
    return this
      .services
      .length > 50
      ? this
        .services
        .slice(0, 50) + '...'
      : this.services;
  }
  // El texto se arma en TS: translate usa el idioma con el que arrancó la página.
  get countdown(): string {
    const reservation = this
      .detail
      ?.reservation;
    if (!reservation) {
      return '';
    }
    const t = (key: string, days = 0) => translate(`reservationCard.countdown.${key}`, { days });
    if (reservation.status === 'CHECKED_IN') {
      return t('inProgress');
    }
    if (reservation.status === 'PENDING') {
      return t('awaitingPayment');
    }
    if (reservation.status === 'CANCELLED') {
      return t('cancelled');
    }
    if (reservation.status === 'NO_SHOW') {
      return translate('enums.reservationStatus.NO_SHOW');
    }
    const now = ApplicationTimeService.now();
    // Usa UTC solo como escala de días calendario. Las fechas ISO sin hora también se interpretan a medianoche UTC.
    // Así la resta no mezcla la hora actual con las fechas de llegada o salida ni desplaza el conteo por zona horaria.
    const today = Date.UTC(now.getFullYear(), now.getMonth(), now.getDate());
    if (reservation.status === 'CHECKED_OUT') {
      const days = Math.max(
        0,
        Math.round((today - Date.parse(reservation.checkOutDate)) / MILLISECONDS_PER_DAY),
      );
      if (days === 0) {
        return t('checkOutToday');
      }
      return t(days === 1 ? 'checkOutAgoOne' : 'checkOutAgoMany', days);
    }
    const days = Math.round(
      (Date.parse(reservation.checkInDate) - today) / MILLISECONDS_PER_DAY,
    );
    if (days > 0) {
      return t(days === 1 ? 'inOne' : 'inMany', days);
    }
    if (days === 0) {
      return t('checkInToday');
    }
    return t(days === -1 ? 'checkInAgoOne' : 'checkInAgoMany', Math.abs(days));
  }
}
