import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, DestroyRef, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import { catchError, EMPTY, exhaustMap, finalize, forkJoin, of, Subject, switchMap, tap } from 'rxjs';
import { HeaderComponent } from '../../components/header/header.component';
import { FooterComponent } from '../../components/footer/footer.component';
import { ButtonComponent } from '../../components/button/button.component';
import { SubscriptionDetailDTO, SubscriptionReceiptDTO } from '../../models/dto/response/subscription-response-dto';
import { ATLAN_PLUS_PRICE } from '../../models/subscription';
import { SubscriptionService } from '../../services/subscription.service';
import { SessionService } from '../../services/session.service';
import { WompiCardConfigDTO } from '../../models/dto/response/wompi-payment-dto';
import { WompiService } from '../../services/wompi.service';

/** Presenta el plan y la autorización del medio que Wompi tokeniza para la renovación. */
@Component({
  selector: 'app-atlan-plus',
  imports: [HeaderComponent, FooterComponent, ButtonComponent, RouterLink, FormsModule, CurrencyPipe, DatePipe, TranslocoPipe],
  templateUrl: './atlan-plus.component.html',
  styleUrl: './atlan-plus.component.scss',
})
export class AtlanPlusComponent {
  private readonly session = inject(SessionService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly service = inject(SubscriptionService);
  private readonly wompi = inject(WompiService);
  private readonly destroyRef = inject(DestroyRef);
  cardConfig: WompiCardConfigDTO | undefined;
  consent = false;
  cardConfigError = false;
  private readonly paySubject = new Subject<string>();
  readonly price = ATLAN_PLUS_PRICE;
  subscription: SubscriptionDetailDTO | undefined;
  receipts: SubscriptionReceiptDTO[] = [];
  loading = true;
  busy = false;
  openingWidget = false;
  error = '';
  loadError = '';


  constructor() {
    this.destroyRef.onDestroy(() => { this.cardConfig = undefined; });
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
        this.consent = false;
        this.cardConfig = undefined;
        this.cardConfigError = false;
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
          switchMap(data => {
            if (data.subscription?.status === 'UP_TO_DATE') {
              return of(data);
            }
            return this
              .wompi
              .cardConfiguration(clientId)
              .pipe(
                tap(config => { this.cardConfig = config; }),
                catchError(() => {
                  this.cardConfigError = true;
                  return of(undefined);
                }),
                switchMap(() => of(data)),
              );
          }),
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
      exhaustMap((cardToken) => {
        const clientId = this.session.clientId();
        const config = this.cardConfig;
        if (clientId === undefined || this.busy || this.loading || !config || !this.consent || this.loadError) {
          return EMPTY;
        }
        this.busy = true;
        this.error = '';
        const request = this.wompi.startSubscription(
          clientId,
          cardToken,
          config,
          this.subscription?.status === 'DELAYED',
        );
        return request.pipe(
          tap(result => {
            if (this.session.clientId() === clientId) {
              void this
                .router
                .navigate(
                  ['/profile'],
                  { queryParams: { reference: result.reference } },
                );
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

  async authorizeCard(): Promise<void> {
    const config = this.cardConfig;
    const clientId = this.session.clientId();
    if (config === undefined || clientId === undefined || this.loading || this.busy
        || this.openingWidget || !this.consent || this.loadError) {
      return;
    }
    this.openingWidget = true;
    this.error = '';
    // Si el cliente sale de la página mientras se descarga o usa la ventana, se descarta el resultado.
    const isCurrent = () => this.cardConfig === config
      && this.consent && this.session.clientId() === clientId;

    try {
      await this.wompi.openCardAuthorization(
        config.publicKey,
        isCurrent,
        cardToken => this.paySubject.next(cardToken),
        () => { this.error = translate('atlanPlus.paymentIntro'); },
      );
    } catch {
      if (isCurrent()) {
        this.error = translate('wompi.unavailable');
      }
    } finally {
      this.openingWidget = false;
    }
  }
}
