import { CardPaymentRequestDTO } from '../../models/dto/request/card-payment-request-dto';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import { catchError, EMPTY, exhaustMap, finalize, forkJoin, Subject, switchMap, tap } from 'rxjs';
import { HeaderComponent } from '../../components/header/header.component';
import { FooterComponent } from '../../components/footer/footer.component';
import { ButtonComponent } from '../../components/button/button.component';
import { SubscriptionDetailDTO, SubscriptionReceiptDTO } from '../../models/dto/response/subscription-response-dto';
import { ATLAN_PLUS_PRICE } from '../../models/subscription';
import { SubscriptionService } from '../../services/subscription.service';
import { SessionService } from '../../services/session.service';
import { BookingPaymentComponent } from '../book-now/components/booking-payment/booking-payment.component';

/** Presenta políticas breves y reutiliza el formulario de tarjeta sin crear una reserva. */
@Component({
  selector: 'app-atlan-plus',
  imports: [HeaderComponent, FooterComponent, ButtonComponent, RouterLink, BookingPaymentComponent, CurrencyPipe, DatePipe, TranslocoPipe],
  templateUrl: './atlan-plus.component.html',
  styleUrl: './atlan-plus.component.scss',
})
export class AtlanPlusComponent {
  private readonly session = inject(SessionService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly service = inject(SubscriptionService);
  private readonly paySubject = new Subject<CardPaymentRequestDTO>();
  readonly price = ATLAN_PLUS_PRICE;
  subscription: SubscriptionDetailDTO | undefined;
  receipts: SubscriptionReceiptDTO[] = [];
  loading = true;
  busy = false;
  error = '';
  loadError = '';


  constructor() {
    this
      .route
      .queryParamMap
      .pipe(
      // switchMap descarta lecturas pendientes del cliente anterior al cambiar el contexto de la URL.
      switchMap(() => {
        this.loading = true;
        this.subscription = undefined;
        this.receipts = [];
        this.error = '';
        const clientId = this.session.clientId();
        if (clientId === undefined) {
          void this
            .router
            .navigate(['/login'], { replaceUrl: true });
          return EMPTY;
        }
        // Lee una vez al entrar o cambiar de cliente. Los cambios externos requieren recargar la página.
        // forkJoin entrega estado e historial juntos cuando terminan ambas peticiones HTTP.
        return forkJoin({
          subscription: this
            .service
            .read(clientId),
          receipts: this
            .service
            .history(clientId),
        }).pipe(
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
      .subscribe((data) => {
      this.subscription = data.subscription;
      this.receipts = data.receipts;
      this.loading = false;
    });
    this
      .paySubject
      .pipe(
      // exhaustMap ignora nuevos envíos hasta acabar el pago actual. No cancela una escritura por otro clic.
      exhaustMap((payment) => {
        const clientId = this.session.clientId();
        if (clientId === undefined || this.busy || this.loading || !!this.loadError) { return EMPTY; }
        this.busy = true;
        this.error = '';
        const request = this
          .subscription
          ?.status === 'DELAYED'
          ? this
            .service
            .pay(clientId, payment) : this
            .service
            .subscribe(clientId, payment);
        return request.pipe(
          tap((subscription) => {
            if (this.session.clientId() === clientId) {
              this.subscription = subscription;
              void this
                .router
                .navigate(['/profile']);
            }
          }),
          catchError(() => {
            this.error = translate('atlanPlus.error');
            return EMPTY;
          }),
          // finalize libera el formulario tanto con éxito como con error o al finalizar la suscripción al flujo.
          finalize(() => { this.busy = false; }),
        );
      }),
      takeUntilDestroyed(),
    )
      .subscribe();
  }

  pay(payment: CardPaymentRequestDTO): void { this
    .paySubject
    .next(payment); }
}
