import { WompiService } from '../../services/wompi.service';
import { CurrencyPipe } from '@angular/common';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import { catchError, combineLatest, EMPTY, exhaustMap, finalize, forkJoin, map, Observable, of, Subject, switchMap, tap, timer } from 'rxjs';
import { AdminHeaderComponent } from '../../components/admin-header/admin-header.component';
import { ButtonComponent } from '../../components/button/button.component';
import { HeaderComponent } from '../../components/header/header.component';
import { ReservationContentComponent } from '../../components/reservation-content/reservation-content.component';
import { SkeletonComponent } from '../../components/skeleton/skeleton.component';
import { ReservationDetailDTO } from '../../models/dto/response/booking-response-dto';
import { canModifyReservation, canPayReservation, MAX_PAYMENT, MIN_PAYMENT } from '../../models/booking';
import { ClientDetailDTO } from '../../models/dto/response/client-detail-dto';
import { ClientService } from '../../services/client.service';
import { ReservationService } from '../../services/reservation.service';
import { apiErrorMessage, apiFieldErrors } from '../../utils/api-error';
import { basePath } from '../../utils/base-path';
import { SessionService } from '../../services/session.service';
import { catchErrorPage, showErrorPage } from '../../utils/error-page';
import { hasMaxDecimals } from '../../utils/form-validators';
import { BookingPaymentComponent } from '../book-now/components/booking-payment/booking-payment.component';
// Import propio: con @defer, la reseña queda en su propio paquete y no pesa en la carga inicial.
import { ReservationRatingComponent } from '../../components/reservation-card/components/reservation-rating/reservation-rating.component';

/** Carga reserva y huésped. El componente de finanzas presenta los cargos y pagos recibidos. */
@Component({
  selector: 'app-reservation-detail',
  imports: [
    SkeletonComponent,
    RouterLink,
    HeaderComponent,
    AdminHeaderComponent,
    ButtonComponent,
    ReservationContentComponent,
    ReservationRatingComponent,
    BookingPaymentComponent,
    CurrencyPipe,
    FormsModule,
    TranslocoPipe,
  ],
  templateUrl: './reservation-detail.component.html',
  styleUrl: './reservation-detail.component.scss',
})
export class ReservationDetailComponent implements OnInit {
  private readonly session = inject(SessionService);
  private readonly paymentSubject = new Subject<number>();
  private readonly wompi = inject(WompiService);
  private readonly cashPaymentSubject = new Subject<number>();
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly reservations = inject(ReservationService);
  private readonly clients = inject(ClientService);
  private readonly destroyRef = inject(DestroyRef);
  private destroyed = false;
  private pdfResetTimer?: ReturnType<typeof setTimeout>;
  downloadingPdf = false;
  pdfComplete = false;
  pdfError = '';
  detail: ReservationDetailDTO | undefined;
  client: ClientDetailDTO | undefined;
  isLoading = true;
  showPayment = false;
  paying = false;
  paymentSaved = false;
  paymentError = '';
  paymentErrors: Record<string, string> = {};
  showCashPayment = false;
  cashAmount: number | null = null;
  cashAmountText = '';
  cashSubmitted = false;
  cashAmountError = '';
  readonly minPayment = MIN_PAYMENT;
  get operatorId(): number | undefined {
    if (basePath(this.route) !== '/operator') {
      return undefined;
    }
    const id = Number(this.session.profile()?.operatorId);
    return Number.isSafeInteger(id) && id > 0 ? id : undefined;
  }
  get canTakeCash(): boolean {
    return this.operatorId !== undefined && !!this.detail && canPayReservation(this.detail);
  }
  get minimumCashPayment(): number {
    return Math.min(MIN_PAYMENT, this
      .detail
      ?.balance ?? 0);
  }
  get cashErrorForAmount(): string {
    if (this.cashAmountError) {
      return this.cashAmountError;
    }
    if (!this.cashSubmitted) {
      return '';
    }
    const amount = this.cashAmount;
    if (amount === null || !Number.isFinite(amount)) {
      return translate('reservations.cash.required');
    }
    if (!hasMaxDecimals(amount, 2)) {
      return translate('validation.payment.amount.decimals');
    }
    if (amount < this.minimumCashPayment || amount > (this
      .detail
      ?.balance ?? 0)) {
      return translate('reservations.cash.range');
    }
    if (amount > MAX_PAYMENT) {
      return translate('validation.payment.amount.max');
    }
    return '';
  }
  get ownsReservation(): boolean {
    return !this.staff && this.session.clientId() !== undefined && this
      .detail
      ?.clientId === this.session.clientId();
  }
  get canModify(): boolean {
    return this.ownsReservation && !!this.detail && canModifyReservation(this.detail);
  }
  get canPay(): boolean {
    return this.ownsReservation && !!this.detail && canPayReservation(this.detail);
  }
  get saved(): boolean {
    return this
      .route
      .snapshot
      .queryParamMap
      .get('saved') === 'true';
  }
  get staff(): boolean {
    return (
      basePath(this.route) === '/admin' ||
      basePath(this.route) === '/operator'
    );
  }
  get staffViewTitleKey(): string {
    if (basePath(this.route) === '/admin') {
      return 'reservations.detail.adminView';
    }
    if (basePath(this.route) === '/operator') {
      return 'reservations.detail.operatorView';
    }
    return '';
  }
  get clientHistoryId(): number | undefined {
    const id = Number(this
      .route
      .snapshot
      .queryParamMap
      .get('clientId'));
    return this.staff && Number.isSafeInteger(id) && id > 0 ? id : undefined;
  }
  // El tablero del operario abre el detalle con ?from=front-desk para cobrar y volver.
  get fromFrontDesk(): boolean {
    return this.staff && this
      .route
      .snapshot
      .queryParamMap
      .get('from') === 'front-desk';
  }
  get backUrl(): string {
    if (this.clientHistoryId !== undefined) {
      return `${basePath(this.route)}/clients/${this.clientHistoryId}`;
    }
    if (this.fromFrontDesk) {
      return basePath(this.route);
    }
    return this.staff ? `${basePath(this.route)}/reservations` : '/profile';
  }
  get backLabelKey(): string {
    if (this.clientHistoryId !== undefined) {
      return 'reservations.detail.backToClient';
    }
    if (this.fromFrontDesk) {
      return 'reservations.detail.backToFrontDesk';
    }
    return this.staff ? 'reservations.detail.backToReservations' : 'reservations.detail.backToMyReservations';
  }
  get editUrl(): string {
    if (!this.staff) {
      return `/reservation/${this
        .detail
        ?.reservation
        .reservationId}/edit`;
    }
    return `${basePath(this.route)}/reservations/${this
      .detail
      ?.reservation
      .reservationId}/edit`;
  }

  ngOnInit(): void {
    this.destroyRef.onDestroy(() => { this.destroyed = true; });
    // exhaustMap evita dos cobros simultáneos por clics repetidos. Al terminar se muestra el saldo del servidor.
    this
      .paymentSubject
      .pipe(
      exhaustMap((payment) => this.performPayment(payment)),
      takeUntilDestroyed(this.destroyRef),
    )
      .subscribe();
    this
      .cashPaymentSubject
      .pipe(
      exhaustMap((amount) => this.performCashPayment(amount)),
      takeUntilDestroyed(this.destroyRef),
    )
      .subscribe();
    combineLatest([this
      .route
      .paramMap, this
      .route
      .queryParamMap])
      .pipe(
        // switchMap descarta la lectura anterior si cambia la ruta para mostrar solo la más reciente.
        switchMap(([params]) => {
          this.detail = undefined;
          this.client = undefined;
          this.isLoading = true;
          this.showPayment = false;
          this.showCashPayment = false;
          this.paymentSaved = false;
          this.paymentError = '';
          this.cashAmountError = '';
          const id = Number(params.get('id'));
          // Una id inválida muestra la pantalla 400. Si la reserva no carga, la que corresponda.
          if (!Number.isSafeInteger(id) || id <= 0) {
            showErrorPage(this.router, this.route, 400);
            return EMPTY;
          }
          return this
            .reservations
            .details(id)
            .pipe(
            switchMap((detail) => {
              if (detail.clientId === undefined) {
                return of({ detail, client: undefined });
              }
              return this
                .clients
                .getById(detail.clientId)
                .pipe(
                map((client) => ({ detail, client })),
                // El huésped es información secundaria. Su ausencia no impide mostrar la reserva.
                catchError(() => of({ detail, client: undefined })),
              );
            }),
            catchErrorPage(this.router, this.route),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((data) => {
        this.detail = data?.detail;
        this.client = data?.client;
        this.isLoading = false;
      });
  }

  downloadPdf(): void {
    const id = this.detail?.reservation.reservationId;
    if (id === undefined || this.downloadingPdf) {
      return;
    }
    clearTimeout(this.pdfResetTimer);
    this.downloadingPdf = true;
    this.pdfComplete = false;
    this.pdfError = '';
    // La espera mínima permite ver la animación. El éxito se muestra solo al recibir el archivo.
    forkJoin({
      pdf: this.reservations.downloadPdf(id),
      animation: timer(1200),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ pdf }) => {
          if (this.detail?.reservation.reservationId !== id) {
            this.downloadingPdf = false;
            return;
          }
          const url = URL.createObjectURL(pdf);
          const link = document.createElement('a');
          link.href = url;
          link.download = `reserva-${id}.pdf`;
          link.click();
          URL.revokeObjectURL(url);
          this.downloadingPdf = false;
          this.pdfComplete = true;
          this.pdfResetTimer = setTimeout(() => { this.pdfComplete = false; }, 1800);
        },
        error: () => {
          this.downloadingPdf = false;
          this.pdfError = translate('accounting.pdfError');
        },
      });
  }

  pay(payment: number): void {
    this
      .paymentSubject
      .next(payment);
  }

  togglePayment(): void {
    if (this.paying) {
      return;
    }
    this.paymentError = '';
    this.paymentErrors = {};
    this.showPayment = !this.showPayment;
  }

  toggleCashPayment(): void {
    if (this.paying) {
      return;
    }
    this.showCashPayment = !this.showCashPayment;
    this.cashAmount = null;
    this.cashAmountText = '';
    this.cashSubmitted = false;
    this.cashAmountError = '';
    this.paymentError = '';
  }

  // El punto separa miles y la coma conserva los centavos. El pago se envía como número.
  updateCashAmount(input: HTMLInputElement): void {
    const original = input.value;
    const cursor = input.selectionStart ?? original.length;
    const beforeCursor = original.slice(0, cursor).replace(/[^0-9,]/g, '').length;
    const parts = original.replace(/[^0-9,]/g, '').split(',');
    const integer = parts[0] ?? '';
    const decimals = parts.slice(1).join('');
    const grouped = integer.replace(/\B(?=(\d{3})+(?!\d))/g, '.');
    this.cashAmountText = grouped + (parts.length > 1 ? ',' + decimals : '');
    this.cashAmount = integer ? Number(integer + (decimals ? '.' + decimals : '')) : null;
    this.cashAmountError = '';
    input.value = this.cashAmountText;

    let position = 0;
    let remaining = beforeCursor;
    while (position < this.cashAmountText.length && remaining > 0) {
      if (this.cashAmountText[position] !== '.') remaining--;
      position++;
    }
    input.setSelectionRange(position, position);
  }

  payCash(): void {
    this.cashSubmitted = true;
    if (!this.canTakeCash || this.paying || this.cashErrorForAmount || this.cashAmount === null) {
      return;
    }
    this
      .cashPaymentSubject
      .next(this.cashAmount);
  }

  private performCashPayment(amount: number): Observable<unknown> {
    const operatorId = this.operatorId;
    const id = this
      .detail
      ?.reservation
      .reservationId;
    if (!this.canTakeCash || this.paying || operatorId === undefined || id === undefined) {
      return EMPTY;
    }
    this.paying = true;
    this.paymentSaved = false;
    this.paymentError = '';
    this.cashAmountError = '';
    return this
      .reservations
      .addCashPayment(id, operatorId, amount)
      .pipe(
      tap((detail) => {
        if (this.operatorId !== operatorId || this
          .detail
          ?.reservation
          .reservationId !== id) {
          return;
        }
        this.detail = detail;
        this.showCashPayment = false;
        this.paymentSaved = true;
      }),
      catchError((error: unknown) => {
        if (this.operatorId !== operatorId || this
          .detail
          ?.reservation
          .reservationId !== id) {
          return EMPTY;
        }
        this.cashAmountError = apiFieldErrors(error)['amount'] ?? '';
        this.paymentError = this.cashAmountError ? '' : apiErrorMessage(error);
        return EMPTY;
      }),
      finalize(() => { this.paying = false; }),
    );
  }

  private performPayment(payment: number): Observable<unknown> {
    const clientId = this.session.clientId();
    const id = this
      .detail
      ?.reservation
      .reservationId;
    if (!this.canPay || this.paying || clientId === undefined || id === undefined) {
      return EMPTY;
    }
    this.paying = true;
    this.paymentSaved = false;
    this.paymentError = '';
    this.paymentErrors = {};
    return this.wompi.startBalance(
      id,
      clientId,
      payment,
    ).pipe(
      switchMap((checkout) => this.wompi.openCheckout(
        checkout,
        () => !this.destroyed
          && this.session.clientId() === clientId
          && this.detail?.reservation.reservationId === id,
      )),
      catchError((error: unknown) => {
        if (this.session.clientId() !== clientId || this
          .detail
          ?.reservation
          .reservationId !== id) {
          return EMPTY;
        }
        for (const [field, message] of Object.entries(apiFieldErrors(error))) {
          if (field.startsWith('initialPayment.')) {
            this.paymentErrors[field.slice('initialPayment.'.length)] = message;
          }
        }
        this.paymentError = Object
          .keys(this.paymentErrors)
          .length ? '' : apiErrorMessage(error);
        return EMPTY;
      }),
      // finalize restablece el botón tanto si el servidor aprueba como si rechaza el pago.
      finalize(() => { this.paying = false; }),
    );
  }
}
