import { BookingDatesComponent } from '../book-now/components/booking-dates/booking-dates.component';
import { AtlanBenefitComponent } from '../../components/atlan-benefit/atlan-benefit.component';
import { CurrencyPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import {
  catchError,
  combineLatest,
  EMPTY,
  exhaustMap,
  finalize,
  forkJoin,
  map,
  Observable,
  of,
  Subject,
  switchMap,
  tap,
} from 'rxjs';
import { AdminHeaderComponent } from '../../components/admin-header/admin-header.component';
import { ButtonComponent } from '../../components/button/button.component';
import { HeaderComponent } from '../../components/header/header.component';
import { ReservationContentComponent } from '../../components/reservation-content/reservation-content.component';
import { SkeletonComponent } from '../../components/skeleton/skeleton.component';
import { ReservationDetailDTO } from '../../models/dto/response/booking-response-dto';
import { BookingStay, canModifyReservation, canPayReservation, MAX_PAYMENT, MIN_PAYMENT, MILLISECONDS_PER_DAY } from '../../models/booking';
import { ClientDetailDTO } from '../../models/dto/response/client-detail-dto';
import { RoomTypeListDTO } from '../../models/dto/response/room-type-list-dto';
import { ServiceListDTO } from '../../models/dto/response/service-list-dto';
import { ActivationStatus } from '../../models/enums/activation-status';
import { ClientService } from '../../services/client.service';
import { ReservationService } from '../../services/reservation.service';
import { RoomTypeService } from '../../services/room-type.service';
import { ServiceService } from '../../services/service.service';
import { apiErrorMessage, apiFieldErrors, clearApiErrors, showApiErrors } from '../../utils/api-error';
import { basePath } from '../../utils/base-path';
import { SessionService } from '../../services/session.service';
import { catchErrorPage, showErrorPage } from '../../utils/error-page';
import { hasMaxDecimals } from '../../utils/form-validators';
import {
  createReservationForm,
  ReservationFieldsComponent,
} from './components/reservation-fields/reservation-fields.component';

/** Coordina la edición y su vista previa. Los campos y sus reglas se definen en ReservationFieldsComponent. */
@Component({
  selector: 'app-reservation-form',
  imports: [AtlanBenefitComponent,
    SkeletonComponent,
    BookingDatesComponent,
    CurrencyPipe,
    // FormsModule controla el formulario de cobro en efectivo, que no usa FormGroup, como en el detalle de la reserva.
    // Sin él, el navegador enviaba ese formulario por su cuenta, recargaba la página y el pago no se registraba.
    FormsModule,
    ReactiveFormsModule,
    RouterLink,
    AdminHeaderComponent,
    HeaderComponent,
    ButtonComponent,
    ReservationContentComponent,
    ReservationFieldsComponent,
    TranslocoPipe,
  ],
  templateUrl: './reservation-form.component.html',
  styleUrl: './reservation-form.component.scss',
})
export class ReservationFormComponent {
  private readonly session = inject(SessionService);
  private readonly saveSubject = new Subject<void>();
  private readonly reservations = inject(ReservationService);
  private readonly clients = inject(ClientService);
  private readonly types = inject(RoomTypeService);
  private readonly hotelServices = inject(ServiceService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  detail: ReservationDetailDTO | undefined;
  client: ClientDetailDTO | undefined;
  roomTypes: RoomTypeListDTO[] = [];
  services: ServiceListDTO[] = [];
  originalServiceIds: number[] = [];
  // Las reglas consultan la llegada guardada y la capacidad de cada tipo cuando ya se cargaron.
  // Va después de roomTypes: los validadores se ejecutan al crear el formulario.
  readonly form = createReservationForm({
    originalCheckIn: () => this
      .detail
      ?.reservation
      .checkInDate,
    originalStatus: () => this
      .detail
      ?.reservation
      .status,
    balance: () => this.previewTotal - (this
      .detail
      ?.paidTotal ?? 0),
    capacity: (roomTypeId) =>
      this
        .roomTypes
        .find((type) => type.roomTypeId === roomTypeId)
        ?.maxCapacity,
  });
  editStep: 'dates' | 'room-types' | 'services' | 'review' = 'dates';
  availableTypes: RoomTypeListDTO[] = [];
  checkingAvailability = false;
  loading = true;
  saving = false;
  submitted = false;
  error = '';
  showCashPayment = false;
  cashAmount: number | null = null;
  cashAmountText = '';
  cashError = '';
  cashSaved = false;
  payingCash = false;
  readonly minPayment = MIN_PAYMENT;

  get canTakeCash(): boolean {
    return this.base === '/operator' && this.session.profile()?.operatorId !== undefined && !!this.detail && canPayReservation(this.detail);
  }

  get minimumCashPayment(): number {
    return Math.min(MIN_PAYMENT, this.detail?.balance ?? 0);
  }

  toggleCashPayment(): void {
    this.showCashPayment = !this.showCashPayment;
    this.cashAmount = null;
    this.cashAmountText = '';
    this.cashError = '';
    this.cashSaved = false;
  }

  // El punto separa miles y la coma representa centavos. El servidor recibe un número.
  updateCashAmount(input: HTMLInputElement): void {
    const cursor = input.selectionStart ?? input.value.length;
    const charactersBeforeCursor = input.value.slice(0, cursor).replace(/[^0-9,]/g, '').length;
    const parts = input.value.replace(/[^0-9,]/g, '').split(',');
    const integer = parts[0] ?? '';
    const decimals = parts.slice(1).join('');
    this.cashAmountText = integer.replace(/\B(?=(\d{3})+(?!\d))/g, '.') + (parts.length > 1 ? ',' + decimals : '');
    this.cashAmount = integer ? Number(integer + (decimals ? '.' + decimals : '')) : null;
    this.cashError = '';
    input.value = this.cashAmountText;
    let position = 0;
    let remaining = charactersBeforeCursor;
    while (position < this.cashAmountText.length && remaining > 0) {
      if (this.cashAmountText[position] !== '.') remaining--;
      position++;
    }
    input.setSelectionRange(position, position);
  }

  payCash(): void {
    const detail = this.detail;
    const operatorId = this.session.profile()?.operatorId;
    const amount = this.cashAmount;
    if (!detail || operatorId === undefined || !this.canTakeCash || this.payingCash || this.saving) return;
    if (amount === null || !Number.isFinite(amount)) {
      this.cashError = translate('reservations.cash.required');
      return;
    }
    if (!hasMaxDecimals(amount, 2)) {
      this.cashError = translate('validation.payment.amount.decimals');
      return;
    }
    if (amount < this.minimumCashPayment || amount > detail.balance || amount > MAX_PAYMENT) {
      this.cashError = translate('reservations.cash.range');
      return;
    }
    // El pago usa el saldo guardado. El borrador de edición permanece intacto hasta que se guarde.
    this.payingCash = true;
    this.cashError = '';
    this.reservations.addCashPayment(detail.reservation.reservationId, operatorId, amount)
      .pipe(takeUntilDestroyed(this.destroyRef), finalize(() => { this.payingCash = false; }))
      .subscribe({
        next: (updated) => {
          if (this.session.profile()?.operatorId !== operatorId || this.detail?.reservation.reservationId !== detail.reservation.reservationId) return;
          this.detail = updated;
          this.showCashPayment = false;
          this.cashSaved = true;
        },
        error: (error: unknown) => {
          this.cashError = apiFieldErrors(error)['amount'] || apiErrorMessage(error);
        }
      });
  }
  get base(): string {
    return basePath(this.route);
  }
  get staffViewTitleKey(): string {
    if (!this.staff) {
      return '';
    }
    return basePath(this.route) === '/admin'
      ? 'reservations.detail.adminView'
      : 'reservations.detail.operatorView';
  }
  get staff(): boolean {
    return basePath(this.route) === '/admin' || basePath(this.route) === '/operator';
  }
  get servicesOnly(): boolean {
    return !this.staff && this
      .detail
      ?.reservation
      .status === 'CHECKED_IN';
  }
  get detailUrl(): string {
    const id = this
      .detail
      ?.reservation
      .reservationId;
    return this.staff ? `${this.base}/reservations/${id}` : `/reservation/${id}`;
  }
  get backUrl(): string {
    return this.staff ? `${this.base}/reservations` : '/profile';
  }
  get editStay(): BookingStay {
    const { checkIn, checkOut, guests } = this
      .form
      .getRawValue();
    return {
      checkIn,
      checkOut,
      guests,
    };
  }
  get selectedRoomTypeName(): string | undefined {
    const selectedId = this
      .form
      .controls.roomTypeId.value;
    return this
      .roomTypes
      .find((type) => type.roomTypeId === selectedId)
      ?.name ?? this.detail?.reservation.roomTypeName;
  }
  get editBalancePreview(): number {
    return Math.max(0, this.previewTotal - this.editPaidTotal);
  }
  get editPaidTotal(): number {
    const detail = this.detail;
    if (!detail) {
      return 0;
    }
    // El importe comprometido con Wompi ya no se puede usar para cubrir la estancia.
    const pendingRefunds = detail.refunds
      .filter((refund) => refund.refundMethod === 'WOMPI' && refund.status === 'PENDING')
      .reduce(
        (total, refund) => total + refund.amount,
        0,
      );
    return Math.round((detail.paidTotal - pendingRefunds) * 100) / 100;
  }
  get refundPreview(): number {
    // Redondear a centavos evita mostrar residuos de las operaciones decimales de JavaScript.
    const paidTotal = this.staff ? this.detail?.paidTotal ?? 0 : this.editPaidTotal;
    return Math.max(0, Math.round((paidTotal - this.previewTotal) * 100) / 100);
  }
  // La vista previa conserva cargos contratados y solo toma el precio actual de los servicios nuevos.
  get previewOriginalTotal(): number {
    const detail = this.detail;
    if (!detail) {
      return 0;
    }
    const draft = this
      .form
      .getRawValue();
    const nights = Math.max(
      0,
      (Date.parse(draft.checkOut) - Date.parse(draft.checkIn)) / MILLISECONDS_PER_DAY,
    );
    let rate = detail.nightlyPrice;
    if (draft.roomTypeId !== detail
      .reservation
      .roomTypeId) {
      const selectedType = this
        .roomTypes
        .find((type) => type.roomTypeId === draft.roomTypeId);
      rate = selectedType?.nightlyPrice ?? 0;
    }
    let charges = 0;
    for (const charge of detail.charges) {
      if (typeof charge.serviceId !== 'number' || draft
        .serviceIds
        .includes(charge.serviceId)) {
        charges += charge.subtotal;
      }
    }
    let additions = 0;
    for (const service of this.services) {
      const selected = draft
        .serviceIds
        .includes(service.serviceId);
      const alreadyCharged = this
        .originalServiceIds
        .includes(service.serviceId);
      if (selected && !alreadyCharged) {
        additions += service.price;
      }
    }
    return (Number.isFinite(nights) ? nights : 0) * rate + charges + additions;
  }
  get previewTotal(): number {
    // La vista previa conserva el beneficio histórico. El backend confirma los importes exactos.
    return Math.round(this.previewOriginalTotal * (this
      .detail
      ?.discountApplied ? 0.8 : 1) * 100) / 100;
  }

  constructor() {
    // exhaustMap ignora nuevos envíos mientras termina el guardado actual.
    this
      .saveSubject
      .pipe(
      exhaustMap(() => this.saveChanges()),
      takeUntilDestroyed(),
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
          this.loading = true;
          this.error = '';
          this.detail = undefined;
          this.client = undefined;
          this.submitted = false;
          if (!this.staff && this.session.clientId() === undefined) {
            void this
              .router
              .navigate(['/login']);
            return EMPTY;
          }
          const id = Number(params.get('id'));
          // Una id inválida muestra la pantalla 400. Si la reserva no carga, la que corresponda.
          if (!Number.isSafeInteger(id) || id < 1) {
            showErrorPage(this.router, this.route, 400);
            return EMPTY;
          }
          // forkJoin espera que terminen todas estas consultas y entrega sus resultados juntos.
          return forkJoin({
            detail: this
              .reservations
              .details(id),
            roomTypes: this
              .types
              .getAll(),
            services: this.staff
              ? this.hotelServices.getAll()
              : this.hotelServices.getCatalog().pipe(
                map((catalog) => catalog.map((service) => ({
                  ...service,
                  activationStatus: ActivationStatus.ACTIVE,
                }))),
              ),
          }).pipe(
            // El catálogo público omite servicios inactivos. Se recuperan los ya contratados para conservarlos visibles.
            switchMap((data) => {
              if (this.staff) {
                return of(data);
              }
              const missingIds = data.detail.charges
                .map((charge) => charge.serviceId)
                .filter((serviceId): serviceId is number => typeof serviceId === 'number')
                .filter((serviceId) => !data.services.some((service) => service.serviceId === serviceId));
              if (missingIds.length === 0) {
                return of(data);
              }
              return forkJoin([...new Set(missingIds)].map((serviceId) => this.hotelServices.getById(serviceId)))
                .pipe(map((contracted) => ({
                  ...data,
                  services: [...data.services, ...contracted],
                })));
            }),
            switchMap((data) => {
              const clientId = data
                .detail
                .clientId;
              if (clientId === undefined) {
                return of({ ...data, client: undefined });
              }
              // La ficha es secundaria. Su ausencia no bloquea la edición de la reserva.
              return this
                .clients
                .getById(clientId)
                .pipe(
                map((client) => ({ ...data, client })),
                catchError(() => of({ ...data, client: undefined })),
              );
            }),
            catchErrorPage(this.router, this.route),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe((data) => {
        if (!this.staff && data
          .detail
          .clientId !== this.session.clientId()) {
          showErrorPage(this.router, this.route, 404);
          return;
        }
        if (data
          .detail
          .reservation
          .status === 'NO_SHOW' || (!this.staff && !canModifyReservation(data.detail))) {
          const id = data
            .detail
            .reservation
            .reservationId;
          void this
            .router
            .navigate(this.staff ? [this.base, 'reservations', id] : ['/reservation', id]);
          return;
        }
        this.loading = false;
        this.detail = data.detail;
        this.client = data.client;
        this.roomTypes = data.roomTypes;
        this.services = data.services;
        this.originalServiceIds = [];
        for (const charge of data
          .detail
          .charges) {
          if (typeof charge.serviceId === 'number') {
            this
              .originalServiceIds
              .push(charge.serviceId);
          }
        }
        const item = data
          .detail
          .reservation;
        this
          .form
          .enable({ emitEvent: false });
        this
          .form
          .reset({
          checkIn: item.checkInDate,
          checkOut: item.checkOutDate,
          guests: item.guestCount,
          roomTypeId: item.roomTypeId ?? 0,
          status: item.status,
          serviceIds: this.originalServiceIds,
        });
        this.editStep = this.servicesOnly ? 'services' : 'dates';
        if (this.servicesOnly) {
          for (const name of ['checkIn', 'checkOut', 'guests', 'roomTypeId', 'status'] as const) {
            this
              .form
              .controls[name]
              .disable({ emitEvent: false });
          }
        }
      });
  }
  // El borrador se queda en pantalla. La consulta orienta al cliente sin apartar ni liberar habitaciones.
  checkEditAvailability(stay: BookingStay): void {
    const clientId = this.session.clientId();
    const detail = this.detail;
    if (!detail || clientId === undefined || this.checkingAvailability) {
      return;
    }
    this.form.patchValue(stay);
    this.availableTypes = [];
    this.error = '';
    this.checkingAvailability = true;
    this.reservations
      .availableForEdit(
        detail.reservation.reservationId,
        clientId,
        stay,
      )
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => { this.checkingAvailability = false; }),
      )
      .subscribe({
        next: (types) => {
          if (this.detail === detail && this.session.clientId() === clientId) {
            this.availableTypes = types;
            this.editStep = 'room-types';
          }
        },
        error: (error: HttpErrorResponse) => {
          if (this.detail === detail) {
            this.error = apiErrorMessage(error);
          }
        },
      });
  }

  chooseEditRoom(roomTypeId: number): void {
    this.form.controls.roomTypeId.setValue(roomTypeId);
    this.editStep = 'services';
    this.error = '';
  }

  save(): void {
    this
      .saveSubject
      .next();
  }

  private saveChanges(): Observable<unknown> {
    if (this.saving || this.payingCash || this.loading || !this.detail || (!this.staff && this.editStep !== 'review')) {
      return EMPTY;
    }
    const clientId = this.session.clientId();
    if (!this.staff && clientId === undefined) {
      return EMPTY;
    }
    this.submitted = true;
    this.error = '';
    clearApiErrors(this.form);
    this
      .form
      .markAllAsTouched();
    // El orden de las fechas, las 90 noches y la capacidad ya los revisan los validadores del formulario.
    if (this
      .form
      .invalid) {
      return EMPTY;
    }
    const draft = this
      .form
      .getRawValue();
    const id = this
      .detail
      .reservation
      .reservationId;
    const destination = this.detailUrl;
    const queryParams = { saved: true };
    this.saving = true;
    const request = !this.staff && clientId !== undefined
      ? this
        .reservations
        .updateForClient(id, clientId, draft)
      : this
        .reservations
        .update(id, draft);
    return request
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        // finalize restablece el estado de guardado tanto si la petición termina bien como si falla.
        finalize(() => {
          this.saving = false;
        }),
      )
      .pipe(
        tap(() => {
          if (this
            .detail
            ?.reservation
            .reservationId !== id || this.session.clientId() !== clientId) {
            return;
          }
          void this
            .router
            .navigate([destination], { queryParams });
        }),
        catchError((error: HttpErrorResponse) => {
          this.error = showApiErrors(this.form, error, {
            checkInDate: 'checkIn',
            checkOutDate: 'checkOut',
            guestCount: 'guests',
            roomType: 'roomTypeId',
            services: 'serviceIds',
          });

          return EMPTY;
        }),
      );
  }
}
