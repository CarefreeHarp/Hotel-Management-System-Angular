import { SessionService } from '../../services/session.service';
import { AsyncPipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import {
  catchError,
  EMPTY,
  exhaustMap,
  finalize,
  map,
  Observable,
  of,
  startWith,
  Subject,
  switchMap,
  takeUntil,
  tap,
  timer,
} from 'rxjs';
import { AdminHeaderComponent } from '../../components/admin-header/admin-header.component';
import { ButtonComponent } from '../../components/button/button.component';
import { SkeletonComponent } from '../../components/skeleton/skeleton.component';
import { RoomToPrepareDTO } from '../../models/dto/response/front-desk-response-dto';
import { NotificationService } from '../../services/notification.service';
import { RoomService } from '../../services/room.service';
import { WorkerService } from '../../services/worker.service';
import { apiErrorMessage } from '../../utils/api-error';
import { catchErrorPage, showErrorPage } from '../../utils/error-page';
import { FrontDeskRoomsComponent } from '../front-desk/components/front-desk-rooms/front-desk-rooms.component';

interface WorkerBoardState {
  loading: boolean;
  rooms?: RoomToPrepareDTO[];
  error: string;
}

interface WorkerNotice {
  title: string;
  message: string;
  error: boolean;
}

/**
 * Inicio del janitor y del laborer. El backend envía solo las habitaciones de su
 * tipo (limpieza o mantenimiento) y el trabajador las marca como listas. Después de
 * cada acción se vuelve a leer la lista: otro trabajador pudo atender la misma habitación.
 */
@Component({
  selector: 'app-worker-board',
  imports: [
    AsyncPipe,
    AdminHeaderComponent,
    ButtonComponent,
    SkeletonComponent,
    FrontDeskRoomsComponent,
    TranslocoPipe,
  ],
  templateUrl: './worker-board.component.html',
  styleUrl: './worker-board.component.scss',
})
export class WorkerBoardComponent {
  private readonly session = inject(SessionService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly workers = inject(WorkerService);
  private readonly rooms = inject(RoomService);
  private readonly notifications = inject(NotificationService);
  private readonly reloadSubject = new Subject<void>();
  private readonly readySubject = new Subject<RoomToPrepareDTO>();
  private readonly toastSubject = new Subject<void>();
  private readonly dismissToastSubject = new Subject<void>();
  busy = false;
  notice: WorkerNotice | null = null;

  // La id de la URL. Si no es un entero positivo vale null.
  private readonly workerId$ = this
    .route
    .paramMap
    .pipe(
    map((params) => {
      const id = Number(this.session.profile()?.workerId);
      return Number.isSafeInteger(id) && id > 0 ? id : null;
    }),
  );

  // Igual que el tablero del operario: una id inválida o inexistente muestra la pantalla de error.
  readonly worker$ = this
    .workerId$
    .pipe(
    switchMap((id) => {
      if (id === null) {
        showErrorPage(this.router, this.route, 400);
        return EMPTY;
      }
      return this
        .workers
        .getById(id)
        .pipe(catchErrorPage(this.router, this.route));
    }),
  );

  readonly state$: Observable<WorkerBoardState> = this
    .workerId$
    .pipe(
    switchMap((id) =>
      id === null
        ? EMPTY
        : this
          .reloadSubject
          .pipe(
          startWith(undefined),
          // switchMap descarta una lectura anterior. La lista visible se conserva hasta que llega la nueva.
          switchMap(() =>
            this
              .workers
              .getRooms(id)
              .pipe(
              map((rooms) => ({ loading: false, rooms, error: '' })),
              // El error queda dentro de la lectura: "Try again" sigue funcionando.
              catchError(() => of({ loading: false, error: translate('workerBoard.loadError') })),
            ),
          ),
        ),
    ),
    startWith({ loading: true, error: '' }),
  );

  constructor() {
    // exhaustMap ignora clics repetidos mientras termina la acción actual.
    this
      .readySubject
      .pipe(
      exhaustMap((room) => this.markRoomReady(room)),
      takeUntilDestroyed(),
    )
      .subscribe();
    // Un aviso de éxito se cierra a los 4,5 segundos. Los errores esperan a que el trabajador los cierre.
    this
      .toastSubject
      .pipe(
      switchMap(() => timer(4500).pipe(takeUntil(this.dismissToastSubject))),
      takeUntilDestroyed(),
    )
      .subscribe(() => (this.notice = null));
    // Un aviso nuevo de su oficio (habitación por limpiar o reparar) recarga la lista sin pulsar Refresh.
    const roles = this
      .session
      .profile()
      ?.roles ?? [];
    const audience = roles.includes('JANITOR') ? 'JANITOR' : roles.includes('LABORER') ? 'LABORER' : undefined;
    if (audience) {
      this
        .notifications
        .arrivals(audience)
        .pipe(takeUntilDestroyed())
        .subscribe(() => this.refresh());
    }
  }

  markReady(room: RoomToPrepareDTO): void {
    this
      .readySubject
      .next(room);
  }

  refresh(): void {
    this
      .reloadSubject
      .next();
  }

  dismissNotice(): void {
    this.notice = null;
    this
      .dismissToastSubject
      .next();
  }

  // Usa el mismo endpoint que el tablero: PUT /rooms/{id}/ready deja la habitación disponible (u ocupada si tiene huésped).
  private markRoomReady(room: RoomToPrepareDTO): Observable<unknown> {
    this.busy = true;
    this.dismissNotice();
    const label = translate(
      'rooms.roomNumber',
      { number: room.number }
    );
    return this
      .rooms
      .markReady(room.roomId)
      .pipe(
      tap(() => {
        this.notice = {
          title: translate('workerBoard.updated'),
          message: translate('frontDesk.notice.ready', { label }),
          error: false,
        };
        this
          .toastSubject
          .next();
      }),
      catchError((error: unknown) => {
        this.notice = {
          title: translate('frontDesk.notice.failed'),
          message: apiErrorMessage(error, 'frontDesk.notice.error'),
          error: true,
        };
        return EMPTY;
      }),
      // Con éxito o error se vuelve a leer la lista para mostrar el estado actual.
      finalize(() => {
        this.busy = false;
        this
          .reloadSubject
          .next();
      }),
    );
  }
}
