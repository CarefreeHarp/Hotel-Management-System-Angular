import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import {
  catchError,
  combineLatest,
  distinctUntilChanged,
  filter,
  map,
  Observable,
  of,
  shareReplay,
  startWith,
  Subject,
  switchMap,
} from 'rxjs';
import { BACKEND_ORIGIN } from '../config/backend-origin';
import { DecorationDTO, DecorationMotif } from '../models/dto/response/decoration-response-dto';
import { ApplicationTimeService } from './application-time.service';
import { SessionProfile, SessionService } from './session.service';

// /account y no /auth: el interceptor solo añade el JWT a las rutas de /auth que lo necesitan.
const API = `${BACKEND_ORIGIN}/account`;

interface LandingDecoration extends DecorationDTO {
  holiday: DecorationMotif | undefined;
  profile: SessionProfile | undefined;
}

/**
 * Ornamento de la portada. El calendario vive en Spring Boot: sin sesión se usa la festividad
 * pública que llega con el reloj (/time) y con sesión se pide el motivo de la cuenta.
 */
@Injectable({ providedIn: 'root' })
export class DecorationService {
  private readonly http = inject(HttpClient);
  private readonly session = inject(SessionService);
  private readonly time = inject(ApplicationTimeService);
  // Avisa que la persona guardó su perfil y pudo cambiar su cumpleaños.
  private readonly preferenceSubject = new Subject<void>();
  // Tarjetas de felicitación ya mostradas en esta visita. Solo vive en memoria: al recargar se reinicia.
  private readonly shownGreetings = new Set<string>();

  // El reloj se consulta cada 500 ms. Solo interesa cuando cambia el día hotelero o la festividad.
  private readonly day$ = this.time.state$.pipe(
    filter((state) => state !== undefined),
    map((state) => ({ date: state.currentDateTime.slice(0, 10), holiday: state.holiday })),
    distinctUntilChanged((previous, current) => previous.date === current.date && previous.holiday === current.holiday),
  );

  /** Reúne el motivo personal y la festividad pública para las tarjetas de la misma fecha. */
  readonly decoration$: Observable<LandingDecoration> = combineLatest([
    this.session.profile$,
    this.day$,
    this.preferenceSubject.pipe(startWith(undefined)),
  ]).pipe(
    // switchMap descarta la respuesta de una sesión o un día que ya cambió.
    switchMap(([profile, day]) => {
      const publicDecoration: DecorationDTO = day.holiday
        ? {
          date: day.date,
          motif: day.holiday,
        }
        : { date: day.date };
      const decoration$ = this.session.token()
        ? this
          .http
          .get<DecorationDTO>(`${API}/decoration`)
          // Si falla la consulta personal se conserva al menos la festividad pública.
          .pipe(catchError(() => of(publicDecoration)))
        : of(publicDecoration);

      return decoration$.pipe(
        map((decoration) => ({
          ...decoration,
          // La respuesta personal puede cruzar la medianoche antes del siguiente sondeo de /time.
          holiday: decoration.date === day.date ? day.holiday : undefined,
          profile,
        })),
      );
    }),
    distinctUntilChanged((previous, current) =>
      previous.date === current.date &&
      previous.motif === current.motif &&
      previous.holiday === current.holiday &&
      previous.profile === current.profile,
    ),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  /** Motivo vigente, o undefined en un día ordinario. */
  readonly motif$: Observable<DecorationMotif | undefined> = this.decoration$.pipe(
    map((decoration) => decoration.motif),
    distinctUntilChanged(),
  );

  /** Vuelve a pedir el motivo después de guardar el perfil con otro cumpleaños. */
  refresh(): void {
    this.preferenceSubject.next();
  }

  /** Marca la tarjeta de esa celebración y persona. Devuelve false si ya se mostró en esta visita. */
  claimGreeting(key: string): boolean {
    if (this.shownGreetings.has(key)) {
      return false;
    }
    this.shownGreetings.add(key);
    return true;
  }
}
