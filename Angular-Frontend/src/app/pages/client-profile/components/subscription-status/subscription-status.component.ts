import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, Input, OnChanges, SimpleChanges, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import { catchError, EMPTY, exhaustMap, finalize, Subject, switchMap, tap } from 'rxjs';
import { ButtonComponent } from '../../../../components/button/button.component';
import { SubscriptionDetailDTO } from '../../../../models/dto/response/subscription-response-dto';
import { ATLAN_PLUS_PRICE } from '../../../../models/subscription';
import { SubscriptionService } from '../../../../services/subscription.service';
import { ReservationCancelDialogComponent } from '../reservation-cancel-dialog/reservation-cancel-dialog.component';

/** Carga el plan al abrir el perfil y lo vuelve a consultar al confirmarse un pago propio. */
@Component({
  selector: 'app-subscription-status',
  imports: [RouterLink, ButtonComponent, DatePipe, CurrencyPipe, TranslocoPipe, ReservationCancelDialogComponent],
  templateUrl: './subscription-status.component.html',
  styleUrl: './subscription-status.component.scss',
})
export class SubscriptionStatusComponent implements OnChanges {
  private readonly service = inject(SubscriptionService);
  private readonly clientSubject = new Subject<number>();
  private readonly cancelSubject = new Subject<void>();
  @Input({ required: true }) clientId: number | undefined;
  @Input() approvedPaymentReference: string | undefined;
  subscription: SubscriptionDetailDTO | undefined;
  loading = true;
  busy = false;
  cancellationOpen = false;
  error = '';
  loadError = '';
  readonly price = ATLAN_PLUS_PRICE;

  constructor() {
    this
      .clientSubject
      .pipe(
      // Descarta una lectura anterior si cambia el cliente o se confirma un pago durante la carga.
      switchMap((id) => {
        return this
          .service
          .read(id)
          .pipe(
          tap(() => { this.loadError = ''; }),
          catchError(() => {
            this.loading = false;
            this.loadError = translate('atlanPlus.error');
            return EMPTY;
          }),
        );
      }),
      takeUntilDestroyed(),
    )
      .subscribe((subscription) => {
      this.subscription = subscription;
      this.loading = false;
    });
    this
      .cancelSubject
      .pipe(
      // exhaustMap evita cancelaciones simultáneas desde este componente mientras termina la petición actual.
      exhaustMap(() => {
        if (this.clientId === undefined || this
          .subscription
          ?.status !== 'UP_TO_DATE' ||
            !this.cancellationOpen) {
          return EMPTY;
        }
        this.busy = true;
        this.error = '';
        return this
          .service
          .cancel(this.clientId)
          .pipe(
          tap(() => {
            this.subscription = undefined;
            this.cancellationOpen = false;
          }),
          catchError(() => {
            this.error = translate('atlanPlus.error');
            // EMPTY termina solo este intento. El diálogo y el flujo de confirmación quedan disponibles para reintentar.
            return EMPTY;
          }),
          finalize(() => { this.busy = false; }),
        );
      }),
      takeUntilDestroyed(),
    )
      .subscribe();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['clientId']) {
      this.subscription = undefined;
      this.error = '';
      this.cancellationOpen = false;
    }
    if (this.clientId === undefined) {
      return;
    }
    const approvedPaymentChanged = changes['approvedPaymentReference'] && this.approvedPaymentReference;
    if (changes['clientId'] || approvedPaymentChanged) {
      this.loading = true;
      this
        .clientSubject
        .next(this.clientId);
    }
  }

  cancel(): void {
    if (!this.busy && this
      .subscription
      ?.status === 'UP_TO_DATE') {
      this.error = '';
      this.cancellationOpen = true;
    }
  }

  confirmCancellation(): void {
    if (!this.busy && this.cancellationOpen) {
      this
        .cancelSubject
        .next();
    }
  }

  dismissCancellation(): void {
    if (!this.busy) {
      this.cancellationOpen = false;
      this.error = '';
    }
  }
}
