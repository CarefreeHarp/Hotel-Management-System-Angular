import { Component, ElementRef, Input, Output, ViewChild } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Subject } from 'rxjs';
import { ReservationDetailDTO } from '../../models/dto/response/booking-response-dto';
import { ReservationStatus } from '../../models/enums/reservation-status';
import { fadeIn } from '../../utils/motion';
import { ButtonComponent } from '../button/button.component';
import { ReservationCardComponent, ReservationRated } from '../reservation-card/reservation-card.component';

/** Comparte las tarjetas y filtros del historial entre cliente y personal. */
@Component({
  selector: 'app-reservation-history',
  imports: [ButtonComponent, ReservationCardComponent, TranslocoPipe],
  templateUrl: './reservation-history.component.html',
  styleUrl: './reservation-history.component.scss',
})
export class ReservationHistoryComponent {
  @Input({ required: true }) reservations: ReservationDetailDTO[] = [];
  @Input() staff = false;
  @Input() guestName = '';
  private readonly cancellationRequestedSubject = new Subject<number>();
  @Output() readonly cancellationRequested = this
    .cancellationRequestedSubject
    .asObservable();

  requestCancellation(id: number): void {
    if (!this.staff) {
      this
        .cancellationRequestedSubject
        .next(id);
    }
  }

  // Reenvía la calificación guardada para que el perfil actualice la reserva y el filtro "pendiente de calificar".
  private readonly ratedSubject = new Subject<ReservationRated>();
  @Output() readonly rated = this
    .ratedSubject
    .asObservable();

  forwardRating(event: ReservationRated): void {
    this
      .ratedSubject
      .next(event);
  }

  selectedFilter: 'all' | ReservationStatus = 'all';
  @ViewChild('cards') private cards?: ElementRef<HTMLElement>;

  /**
   * Cambia el filtro y funde las tarjetas que quedan. Las que siguen visibles son los mismos elementos,
   * así que sin el fundido el cambio pasaría desapercibido cuando el filtro deja casi las mismas reservas.
   */
  selectFilter(status: 'all' | ReservationStatus): void {
    if (status === this.selectedFilter) {
      return;
    }
    this.selectedFilter = status;
    fadeIn(this.cards?.nativeElement, 120);
  }

  // labelKey es la clave de traducción de cada filtro.
  private readonly clientFilters: {
    labelKey: string;
    status: 'all' | ReservationStatus;
  }[] = [
      { labelKey: 'reservationHistory.filters.all', status: 'all' },
      { labelKey: 'reservationHistory.filters.upcoming', status: ReservationStatus.CONFIRMED },
      { labelKey: 'reservationHistory.filters.inProgress', status: ReservationStatus.CHECKED_IN },
      { labelKey: 'reservationHistory.filters.awaitingReview', status: ReservationStatus.CHECKED_OUT },
      { labelKey: 'reservationHistory.filters.awaitingPayment', status: ReservationStatus.PENDING },
      { labelKey: 'reservationHistory.filters.cancelled', status: ReservationStatus.CANCELLED },
      { labelKey: 'enums.reservationStatus.NO_SHOW', status: ReservationStatus.NO_SHOW },
    ];
  // Cliente y personal comparten las reservas. Cambian únicamente las etiquetas de sus filtros.
  get filters(): { labelKey: string; status: 'all' | ReservationStatus }[] {
    return this.staff
      ? [
        { labelKey: 'reservationHistory.filters.all', status: 'all' },
        ...Object
          .values(ReservationStatus)
          .map((status) => ({
          labelKey: `enums.reservationStatus.${status}`,
          status,
        })),
      ]
      : this.clientFilters;
  }
  get filteredReservations(): ReservationDetailDTO[] {
    // Para el cliente, "pendiente de calificar" son las estancias terminadas que aún no tienen estrellas.
    const awaitingReview = !this.staff && this.selectedFilter === ReservationStatus.CHECKED_OUT;
    return this.selectedFilter === 'all'
      ? this.reservations
      : this
        .reservations
        .filter(
        (detail) => detail
          .reservation
          .status === this.selectedFilter && !(awaitingReview && detail.rating),
      );
  }
}
