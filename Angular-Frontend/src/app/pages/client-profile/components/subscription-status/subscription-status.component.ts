import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, Input, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import { BehaviorSubject, catchError, distinctUntilChanged, EMPTY, exhaustMap, finalize, Subject, switchMap, tap } from 'rxjs';
import { ButtonComponent } from '../../../../components/button/button.component';
import { SubscriptionDetailDTO } from '../../../../models/dto/response/subscription-response-dto';
import { ATLAN_PLUS_PRICE } from '../../../../models/subscription';
import { SubscriptionService } from '../../../../services/subscription.service';
import { ReservationCancelDialogComponent } from '../reservation-cancel-dialog/reservation-cancel-dialog.component';

/** Consulta el estado del plan al cargar el perfil. Los cambios externos se ven al recargar la página. */
@Component({
  selector: 'app-subscription-status',
  imports: [RouterLink, ButtonComponent, DatePipe, CurrencyPipe, TranslocoPipe, ReservationCancelDialogComponent],
  templateUrl: './subscription-status.component.html',
  styleUrl: './subscription-status.component.scss',
})
export class SubscriptionStatusComponent {
  private readonly service = inject(SubscriptionService);
  private readonly clientSubject = new BehaviorSubject<number | undefined>(undefined);
  private readonly cancelSubject = new Subject<void>();
  id: number | undefined;
  @Input({ required: true }) set clientId(value: number) {
    if (this.id !== value) {
      this.loading = true;
      this.subscription = undefined;
      this.error = '';
      this.cancellationOpen = false;
    }
    this.id = value;
    this
      .clientSubject
      .next(value);
  }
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
      // Evita repetir la lectura del mismo cliente y descarta la anterior si cambia el identificador.
      distinctUntilChanged(),
      switchMap((id) => {
        if (id === undefined) {
          return EMPTY;
        }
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
        if (this.id === undefined || this
          .subscription
          ?.status !== 'UP_TO_DATE' ||
            !this.cancellationOpen) {
          return EMPTY;
        }
        this.busy = true;
        this.error = '';
        return this
          .service
          .cancel(this.id)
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
