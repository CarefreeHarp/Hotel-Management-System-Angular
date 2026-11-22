import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  ActivatedRoute,
  ParamMap,
  Params,
  Router,
  RouterLink,
} from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import {
  catchError, distinctUntilChanged, EMPTY, exhaustMap, finalize, forkJoin,
  map, Observable, of, Subject, switchMap, tap
} from 'rxjs';
import { HeaderComponent } from '../../components/header/header.component';
import { SkeletonComponent } from '../../components/skeleton/skeleton.component';
import { BookingFloorRoomDTO, BookingQuoteDTO, RoomTypeAvailabilityDTO } from '../../models/dto/response/booking-response-dto';
import { BookingDraft, BookingStay, BookingStep, validStay } from '../../models/booking';
import { ServiceCatalogDTO } from '../../models/dto/response/service-catalog-dto';
import { ReservationService } from '../../services/reservation.service';
import { ServiceService } from '../../services/service.service';
import { SubscriptionService } from '../../services/subscription.service';
import { apiErrorMessage, apiFieldErrors } from '../../utils/api-error';
import { SessionService } from '../../services/session.service';
import { WompiService } from '../../services/wompi.service';
import { errorPageCode, showErrorPage } from '../../utils/error-page';
import { BookingCheckoutComponent } from './components/booking-checkout/booking-checkout.component';
import { BookingDatesComponent } from './components/booking-dates/booking-dates.component';
import { BookingFloorComponent } from './components/booking-floor/booking-floor.component';
import { BookingPaymentComponent } from './components/booking-payment/booking-payment.component';
import { BookingRoomTypesComponent } from './components/booking-room-types/booking-room-types.component';
import { BookingServicesComponent } from './components/booking-services/booking-services.component';
import { AtlanPlusOfferDialogComponent } from './components/atlan-plus-offer-dialog/atlan-plus-offer-dialog.component';
/** Coordina los pasos desde la URL. Cada componente hijo presenta y emite los datos de su paso. */
@Component({
  selector: 'app-book-now',
  imports: [
    NgTemplateOutlet,
    SkeletonComponent,
    HeaderComponent,
    RouterLink,
    BookingDatesComponent,
    BookingFloorComponent,
    BookingRoomTypesComponent,
    BookingServicesComponent,
    BookingCheckoutComponent,
    BookingPaymentComponent,
    AtlanPlusOfferDialogComponent,
    TranslocoPipe,
  ],
  templateUrl: './book-now.component.html',
  styleUrl: './book-now.component.scss',
})
export class BookNowComponent {
  private readonly session = inject(SessionService);
  get currentClientId(): number | undefined {
    return this.session.clientId();
  }

  private readonly confirmSubject = new Subject<number | undefined>();
  private readonly holdSubject = new Subject<BookingFloorRoomDTO | undefined>();
  private readonly wompi = inject(WompiService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly reservations = inject(ReservationService);
  private readonly services = inject(ServiceService);
  private readonly subscriptions = inject(SubscriptionService);
  private readonly destroyRef = inject(DestroyRef);
  private destroyed = false;
  readonly steps: BookingStep[] = [
    'dates',
    'room-types',
    'floor',
    'services',
    'checkout',
    'payment',
  ];
  readonly progressLabels = [
    'booking.steps.dates',
    'booking.steps.room',
    'booking.steps.floor',
    'booking.steps.services',
    'booking.steps.payment',
  ];
  step: BookingStep = 'dates';
  get progressIndex(): number {
    // El resumen y el formulario de pago comparten el último tramo del indicador.
    return Math.min(
      this.steps.indexOf(this.step),
      this.progressLabels.length - 1,
    );
  }

  // Sentido del último cambio de paso: al volver, el contenido entra deslizándose en sentido inverso.
  goingBack = false;
  stay: BookingStay = { checkIn: '', checkOut: '', guests: 1 };
  draft: BookingDraft | undefined;
  types: RoomTypeAvailabilityDTO[] = [];
  floorRooms: BookingFloorRoomDTO[] = [];
  selectedFloor: number | undefined;
  catalog: ServiceCatalogDTO[] = [];
  quote: BookingQuoteDTO | undefined;
  loading = false;
  busy = false;
  showPlanOffer = false;
  hasSubscription = false;
  error = '';
  // Errores del importe que devuelve el backend.
  paymentErrors: Record<string, string> = {};
  private pendingError = '';
  clientId: number | undefined;
  readonly profileUrl = '/profile';

  constructor() {
    this.destroyRef.onDestroy(() => { this.destroyed = true; });
    // exhaustMap mantiene un solo guardado activo sin cancelar una reserva por otro clic.
    this
      .confirmSubject
      .pipe(
      exhaustMap((payment) => this.createReservation(payment)),
      takeUntilDestroyed(),
    )
      .subscribe();
    this
      .holdSubject
      .pipe(
        exhaustMap(room => this.holdRoom(room)),
        takeUntilDestroyed(),
      )
      .subscribe();
  }

  ngOnInit(): void {
    // distinctUntilChanged consulta el plan solo al entrar o cambiar de cliente, no al navegar entre pasos.
    this
      .route
      .queryParamMap
      .pipe(
      map(() => this.session.clientId()),
      distinctUntilChanged(),
      switchMap((clientId) => {
        this.showPlanOffer = false;
        this.hasSubscription = false;
        if (clientId === undefined) {
          return EMPTY;
        }
        // Si falla esta lectura opcional, se puede seguir reservando sin mostrar una oferta basada en un estado desconocido.
        return this
          .subscriptions
          .read(clientId)
          .pipe(catchError(() => EMPTY));
      }),
      takeUntilDestroyed(this.destroyRef),
    )
      .subscribe((subscription) => {
      // DELAYED también conserva el beneficio. Solo la ausencia de una suscripción permite mostrar la invitación.
      this.hasSubscription = subscription !== undefined;
      this.showPlanOffer = subscription === undefined;
    });
    this
      .route
      .queryParamMap
      .pipe(
        // Solo la lectura del paso se cancela al navegar. Guardar una reserva es una operación aparte.
        // switchMap descarta la lectura anterior si cambia la ruta para mostrar solo la más reciente.
        switchMap((params) => this.loadBookingStep(params)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => (this.loading = false));
  }
  /** Reconstruye el borrador desde la URL y corrige los pasos que aún no tienen sus datos previos. */
  private loadBookingStep(params: ParamMap): Observable<null> {
    this.clientId = this.session.clientId();
    if (this.clientId === undefined) {
      void this
        .router
        .navigate(['/login'], { replaceUrl: true });
      return of(null);
    }
    const step = params.get('step');
    const nextStep: BookingStep = this.isStep(step) ? step : 'dates';
    this.goingBack = this
      .steps
      .indexOf(nextStep) < this
      .steps
      .indexOf(this.step);
    this.step = nextStep;
    this.error = this.pendingError;
    this.pendingError = '';
    this.paymentErrors = {};
    this.types = [];
    this.floorRooms = [];
    this.quote = undefined;
    this.stay = {
      checkIn: params.get('check-in') ?? '',
      checkOut: params.get('check-out') ?? '',
      guests: Number(params.get('guests') ?? 1),
    };
    const roomTypeId = Number(params.get('room-type'));
    const roomId = Number(params.get('room'));
    const floor = Number(params.get('floor'));
    this.selectedFloor = Number.isInteger(floor) && floor >= 40 && floor <= 50 ? floor : undefined;
    const rawIds = params.getAll('service-ids');
    const serviceIds = rawIds
      .map(Number)
      .filter((value) => Number.isSafeInteger(value) && value > 0);
    this.draft = {
      ...this.stay,
      roomTypeId,
      serviceIds,
      ...(Number.isSafeInteger(roomId) && roomId > 0 ? { roomId } : {}),
      ...(params.get('assignment') === 'automatic' ? { automaticAssignment: true } : {}),
    };
    if (!step || !this.isStep(step)) {
      void this.go('dates', {}, true);
      return of(null);
    }
    if (this.step !== 'dates' && !validStay(this.stay)) {
      void this.go('dates', {}, true);
      return of(null);
    }
    if (
      ['floor', 'services', 'checkout', 'payment'].includes(this.step) &&
      (!Number.isSafeInteger(roomTypeId) || roomTypeId < 1)
    ) {
      void this.go('room-types', {}, true);
      return of(null);
    }
    if (this.step === 'dates') {
      this.loading = false;
      return of(null);
    }
    return this.loadStepData(this.draft);
  }

  /** Carga únicamente los datos del paso actual. La tarjeta nunca forma parte del borrador. */
  private loadStepData(draft: BookingDraft): Observable<null> {
    this.loading = true;
    if (this.step === 'room-types') {
      return this
        .reservations
        .available(this.stay)
        .pipe(
        map((types) => {
          this.types = types;
          return null;
        }),
        catchError((error) => this.failed(error)),
      );
    }
    if (this.step === 'floor') {
      return this
        .reservations
        .floorRooms(this.stay, this.clientId)
        .pipe(
          map((rooms) => {
            this.floorRooms = rooms;
            return null;
          }),
          catchError((error) => this.failed(error)),
        );
    }
    // forkJoin espera que terminen todas estas consultas y entrega sus resultados juntos.
    return forkJoin({
      quote: this
        .reservations
        .quote(draft, this.session.clientId()),
      catalog: this
        .services
        .getCatalog(),
    }).pipe(
      map((data) => {
        this.quote = data.quote;
        this.catalog = data.catalog;
        return null;
      }),
      catchError((error) => this.failed(error)),
    );
  }

  // Si el servidor falla o no responde, el paso no puede mostrarse: pantalla de error.
  // Los 4xx son reglas de la reserva (fechas, capacidad, disponibilidad) y su motivo
  // se muestra aquí, junto a los botones para cambiar las fechas o volver al paso anterior.
  private failed(error: HttpErrorResponse): Observable<null> {
    const code = errorPageCode(error);
    if (code >= 500) {
      showErrorPage(this.router, this.route, code);
      return EMPTY;
    }
    this.error = this.bookingError(error);
    return of(null);
  }

  private bookingError(error: HttpErrorResponse): string {
    return apiErrorMessage(error, 'booking.error');
  }

  private isStep(value: string | null): value is BookingStep {
    return (
      value === 'dates' ||
      value === 'room-types' ||
      value === 'floor' ||
      value === 'services' ||
      value === 'checkout' ||
      value === 'payment'
    );
  }

  go(
    step: BookingStep,
    queryParams: Params = {},
    replaceUrl = false,
  ): Promise<boolean> {
    // html usa scroll-behavior: smooth y el router subiría la página despacio mientras el paso nuevo
    // ya se está animando. Al subir al instante, la página está quieta cuando entra el paso y su transición se ve.
    window.scrollTo({ top: 0, behavior: 'instant' });
    return this
      .router
      .navigate([], {
      relativeTo: this.route,
      queryParams: { ...queryParams, step },
      queryParamsHandling: 'merge',
      replaceUrl,
    });
  }
  // Cambiar las fechas invalida el tipo y los servicios de los pasos posteriores.
  chooseDates(stay: BookingStay): void {
    void this.go('room-types', {
      'check-in': stay.checkIn,
      'check-out': stay.checkOut,
      guests: stay.guests,
      'room-type': null,
      room: null,
      floor: null,
      assignment: null,
      'service-ids': null,
    });
  }

  chooseType(id: number): void {
    void this.go('floor', {
      'room-type': id,
      room: null,
      floor: null,
      assignment: null,
      'service-ids': null,
    });
  }

  chooseRoom(room?: BookingFloorRoomDTO): void {
    this.holdSubject.next(room);
  }

  private holdRoom(room?: BookingFloorRoomDTO): Observable<unknown> {
    const draft = this.draft;
    const clientId = this.clientId;
    if (!draft || clientId === undefined || this.busy) {
      return EMPTY;
    }
    const assignedDraft: BookingDraft = {
      checkIn: draft.checkIn,
      checkOut: draft.checkOut,
      guests: draft.guests,
      roomTypeId: room?.roomTypeId ?? draft.roomTypeId,
      serviceIds: draft.serviceIds,
      ...(room ? { roomId: room.roomId } : { automaticAssignment: true }),
    };
    this.busy = true;
    this.error = '';
    return this.wompi.holdRoom(
      clientId,
      assignedDraft,
    ).pipe(
      tap(hold => {
        void this.go('services', {
          'room-type': assignedDraft.roomTypeId,
          room: hold.roomId,
          floor: hold.floor,
          assignment: null,
        });
      }),
      catchError((error: HttpErrorResponse) => {
        this.error = this.bookingError(error);
        return EMPTY;
      }),
      finalize(() => { this.busy = false; }),
    );
  }

  chooseServices(ids: number[]): void {
    void this.go('checkout', { 'service-ids': ids.length ? ids : null });
  }

  back(): void {
    const index = this
      .steps
      .indexOf(this.step);
    const previous = this.steps[index - 1];
    if (previous) {
      void this.go(previous);
    }
  }
  // Pay later crea la reserva pendiente. Con un importe se abre el checkout de Wompi.
  confirm(payment?: number): void {
    this
      .confirmSubject
      .next(payment);
  }

  private createReservation(payment?: number): Observable<unknown> {
    const clientId = this.clientId;
    if (!this.draft || !this.quote || this.busy || clientId === undefined) {
      return EMPTY;
    }
    const selectedRoomId = this.draft.roomId;
    this.busy = true;
    this.error = '';
    this.paymentErrors = {};
    const request: Observable<unknown> = payment === undefined
      ? this.reservations.create(clientId, this.draft).pipe(
        tap(() => { void this.router.navigate(['/profile'], { replaceUrl: true }); }),
      )
      : this.wompi.startBooking(clientId, this.draft, payment).pipe(
        switchMap((checkout) => this.wompi.openCheckout(
          checkout,
          () => !this.destroyed && this.session.clientId() === clientId,
        )),
      );
    return request.pipe(
        catchError((error: HttpErrorResponse) => {
          this.busy = false;
          this.showPaymentErrors(error);
          if (error.status === 409) {
            this.pendingError = this.error;
            if (selectedRoomId !== undefined && apiFieldErrors(error)['roomId']) {
              void this.go('floor', { room: null });
            } else {
              void this.go('room-types', {
                'room-type': null,
                room: null,
                floor: null,
                assignment: null,
                'service-ids': null,
              });
            }
          }

          return EMPTY;
        }),
        finalize(() => { this.busy = false; }),
      );
  }

  /** Separa los errores del importe de los mensajes generales de la reserva. */
  private showPaymentErrors(error: HttpErrorResponse): void {
    const payment: Record<string, string> = {};
    const others: string[] = [];
    for (const [field, message] of Object.entries(apiFieldErrors(error))) {
      if (field.startsWith('initialPayment.')) {
        payment[field.slice('initialPayment.'.length)] = message;
      }
      else {
        others.push(message);
      }
    }
    this.paymentErrors = payment;
    this.error = Object
      .keys(payment)
      .length
      ? others.join(' ')
      : this.bookingError(error);
  }

}
