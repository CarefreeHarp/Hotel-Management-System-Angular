import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslocoPipe, translate } from '@jsverse/transloco';
import {
  EMPTY, Observable, Subject, catchError, concatMap, exhaustMap, finalize,
  filter, forkJoin, merge, of, switchMap, tap,
} from 'rxjs';
import { ButtonComponent } from '../../components/button/button.component';
import { ClientInfoComponent } from '../../components/client-info/client-info.component';
import { HeaderComponent } from '../../components/header/header.component';
import { PageHeadingComponent } from '../../components/page-heading/page-heading.component';
import { ReservationHistoryComponent } from '../../components/reservation-history/reservation-history.component';
import { SkeletonComponent } from '../../components/skeleton/skeleton.component';
import { ReservationDetailDTO } from '../../models/dto/response/booking-response-dto';
import { ClientDetailDTO } from '../../models/dto/response/client-detail-dto';
import { WompiPaymentResultDTO, WompiPaymentStatus } from '../../models/dto/response/wompi-payment-dto';
import { ClientService } from '../../services/client.service';
import { AuthService } from '../../services/auth.service';
import { ReservationService } from '../../services/reservation.service';
import { WompiService } from '../../services/wompi.service';
import { apiErrorMessage } from '../../utils/api-error';
import { SessionService } from '../../services/session.service';
import { catchErrorPage } from '../../utils/error-page';
import { SubscriptionStatusComponent } from './components/subscription-status/subscription-status.component';
import { ReservationCancelDialogComponent } from './components/reservation-cancel-dialog/reservation-cancel-dialog.component';

// Carga el cliente de la sesión y reutiliza el historial compartido para presentar sus reservas.
@Component({
  selector: 'app-client-profile',
  imports: [
    SubscriptionStatusComponent,
    SkeletonComponent,
    RouterLink,
    HeaderComponent,
    PageHeadingComponent,
    ButtonComponent,
    ClientInfoComponent,
    ReservationHistoryComponent,
    ReservationCancelDialogComponent,
    TranslocoPipe,
  ],
  templateUrl: './client-profile.component.html',
  styleUrl: './client-profile.component.scss',
})
export class ClientProfileComponent implements OnInit {
  private readonly session = inject(SessionService);
  private readonly auth = inject(AuthService);

  private readonly cancellationSubject = new Subject<number>();
  pendingCancellationId: number | undefined;
  isCancelling = false;
  cancellationError = '';

  private readonly actionSubject = new Subject<void>();
  private readonly clients = inject(ClientService);
  private readonly reservationsService = inject(ReservationService);
  private readonly wompi = inject(WompiService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  client: ClientDetailDTO | undefined;
  reservations: ReservationDetailDTO[] = [];
  isLoading = true;
  isDeleting = false;
  saved = false;
  errorMessage = '';
  paymentStatus: WompiPaymentStatus | 'UNAVAILABLE' | undefined;
  approvedReservationId: number | undefined;
  approvedSubscriptionPayment: string | undefined;

  constructor() {
    // Una confirmación en curso no debe iniciar otra escritura ni cancelarse por un segundo clic.
    this
      .cancellationSubject
      .pipe(
      exhaustMap((id) => this.performCancellation(id)),
      takeUntilDestroyed(),
    )
      .subscribe();
    // exhaustMap evita ejecutar otra acción mientras termina la petición actual.
    this
      .actionSubject
      .pipe(
      exhaustMap(() => this.performAction()),
      takeUntilDestroyed(),
    )
      .subscribe();
  }
  ngOnInit(): void {
    this
      .route
      .queryParamMap
      .pipe(
        // switchMap descarta la lectura anterior si cambia la ruta para mostrar solo la más reciente.
        switchMap((params) => {
          const id = this.session.clientId();
          this.pendingCancellationId = undefined;
          this.cancellationError = '';
          this.client = undefined;
          this.reservations = [];
          this.isLoading = true;
          this.paymentStatus = undefined;
          this.approvedReservationId = undefined;
          this.approvedSubscriptionPayment = undefined;
          this.saved = params.get('saved') === 'true';
          if (id === undefined) {
            void this
              .router
              .navigate(['/login'], { replaceUrl: true });
            return of(undefined);
          }
          const reference = params.get('reference');
          const approvedReservation = reference
            ? this.watchPaymentReturn(
              id,
              reference,
              params.get('id'),
            ).pipe(filter((result) => result.status === 'APPROVED' && result.reservationId != null))
            : EMPTY;

          // El perfil carga en paralelo al seguimiento. Una reserva aprobada vuelve a leer el historial ya actualizado.
          return merge(
            of(undefined),
            approvedReservation,
          ).pipe(
            switchMap(() => forkJoin({
              client: this.clients.getById(id),
              reservations: this.reservationsService.history(id),
            })),
            catchErrorPage(
              this.router,
              this.route,
            ),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((data) => {
        this.client = data?.client;
        this.reservations = data?.reservations ?? [];
        this.isLoading = false;
      });
  }

  /** Presenta el estado del cobro en el perfil y actualiza el plan solo al recibir su aprobación. */
  private watchPaymentReturn(
    clientId: number,
    reference: string,
    transactionId: string | null,
  ): Observable<WompiPaymentResultDTO> {
    this.paymentStatus = 'PENDING';
    return this
      .wompi
      .watchResult(
        clientId,
        reference,
        transactionId,
      )
      .pipe(
        tap((result) => {
          this.paymentStatus = result.status;
          if (result.status === 'APPROVED') {
            // Las aprobaciones de reserva incluyen su ID. Las de AtlanPlus+ actualizan solo el panel del plan.
            this.approvedReservationId = result.reservationId ?? undefined;
            if (this.approvedReservationId === undefined) {
              this.approvedSubscriptionPayment = result.reference;
            }
          }
        }),
        catchError(() => {
          this.paymentStatus = 'UNAVAILABLE';
          return EMPTY;
        }),
      );
  }

  get pendingCancellation(): ReservationDetailDTO | undefined {
    return this
      .reservations
      .find((detail) =>
      detail
        .reservation
        .reservationId === this.pendingCancellationId,
    );
  }

  requestCancellation(id: number): void {
    if (this.isCancelling || this.pendingCancellationId !== undefined) {
      return;
    }
    this.cancellationError = '';
    this.pendingCancellationId = id;
  }

  dismissCancellation(): void {
    if (this.isCancelling) {
      return;
    }
    this.pendingCancellationId = undefined;
    this.cancellationError = '';
  }

  confirmCancellation(): void {
    if (this.pendingCancellationId !== undefined && !this.isCancelling) {
      this
        .cancellationSubject
        .next(this.pendingCancellationId);
    }
  }

  /** Cancela y vuelve a leer el detalle para actualizar tarjeta y filtros con el estado persistido. */
  private performCancellation(id: number): Observable<unknown> {
    const clientId = this.session.clientId();
    if (clientId === undefined) {
      return EMPTY;
    }
    this.isCancelling = true;
    this.cancellationError = '';
    return this
      .reservationsService
      .cancel(id)
      .pipe(
      // La lectura espera la escritura. Un cambio de filtro no interrumpe la cancelación.
      concatMap(() => this
        .reservationsService
        .details(id)),
      tap((detail) => {
        // Una respuesta tardía no debe modificar el perfil de otro cliente tras cambiar la sesión.
        if (this.session.clientId() !== clientId) {
          return;
        }
        this.reservations = this
          .reservations
          .map((current) =>
          current
            .reservation
            .reservationId === id ? detail : current,
        );
        this.pendingCancellationId = undefined;
      }),
      catchError((error: HttpErrorResponse) => {
        if (this.session.clientId() === clientId) {
          this.cancellationError = apiErrorMessage(error, 'profile.cancel.error');
        }
        return EMPTY;
      }),
      finalize(() => {
        this.isCancelling = false;
      }),
    );
  }

  deleteAccount(): void {
    this
      .actionSubject
      .next();
  }

  private performAction(): Observable<unknown> {
    if (
      !this.client ||
      this.isDeleting ||
      !confirm(translate('profile.confirmDelete'))
    ) {
      return EMPTY;
    }
    this.isDeleting = true;
    this.errorMessage = '';
    return this
      .clients
      .delete(this
        .client
        .clientId)
      .pipe(
        tap(() => {
          // Al borrar la cuenta también se elimina la credencial que ya no representa una cuenta existente.
          this.auth.clearDeletedAccount();
          void this
            .router
            .navigate(['/']);
        }),
        catchError((error: HttpErrorResponse) => {
          this.errorMessage = apiErrorMessage(error, 'profile.deleteError');
          this.isDeleting = false;

          return EMPTY;
        }),
      );
  }
}
