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
import { DecorationDTO, DecorationMotif } from '../models/dto/response/decoration-response-dto';
import { ApplicationTimeService } from './application-time.service';
import { SessionService } from './session.service';

// /account y no /auth: el interceptor solo añade el JWT a las rutas de /auth que lo necesitan.
const API = 'http://localhost:8080/account';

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

  // Otra sesión (iniciar, cerrar o cambiar de cuenta) es otro token.
  private readonly token$ = this.session.profile$.pipe(
    map(() => this.session.token()),
    distinctUntilChanged(),
  );

  /** Fecha hotelera y motivo vigente. Se actualiza al cambiar de día, sesión o perfil. */
  readonly decoration$: Observable<DecorationDTO> = combineLatest([
    this.token$,
    this.day$,
    this.preferenceSubject.pipe(startWith(undefined)),
  ]).pipe(
    // switchMap descarta la respuesta de una sesión o un día que ya cambió.
    switchMap(([token, day]) => {
      const holiday: DecorationDTO = day.holiday ? { date: day.date, motif: day.holiday } : { date: day.date };
      return token
        ? this
          .http
          .get<DecorationDTO>(`${API}/decoration`)
          // Si falla la consulta personal se conserva al menos la festividad pública.
          .pipe(catchError(() => of(holiday)))
        : of(holiday);
    }),
    distinctUntilChanged((previous, current) => previous.date === current.date && previous.motif === current.motif),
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
