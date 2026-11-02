import { HttpClient } from '@angular/common/http';
import { DestroyRef, inject, Injectable } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, exhaustMap, firstValueFrom, of, tap, timer } from 'rxjs';
import { TimeState } from '../models/time-state';

/** Replica el reloj del backend. Los consumidores nunca consultan la hora del equipo del usuario. */
@Injectable({ providedIn: 'root' })
export class ApplicationTimeService {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly api = 'http://localhost:8080/time';
  private readonly stateSubject = new BehaviorSubject<TimeState | undefined>(undefined);
  readonly state$ = this.stateSubject.asObservable();
  private static currentDateTime = '1970-01-01T00:00:00';

  /** Devuelve una copia para que cálculos de calendario no modifiquen la última lectura del servidor. */
  static now(): Date {
    return new Date(ApplicationTimeService.currentDateTime);
  }

  async initialize(): Promise<void> {
    // firstValueFrom convierte la primera respuesta HTTP en la promesa que Angular espera antes de arrancar las páginas.
    await firstValueFrom(this.http.get<TimeState>(this.api).pipe(
      tap((state) => this.update(state)),
      // Sin backend se conservan las pantallas de error existentes. Nunca se inventa una hora local.
      catchError(() => of(undefined)),
    ));
    // Solo el reloj se consulta cada 500 ms. exhaustMap omite ticks si la lectura anterior aún no terminó.
    // takeUntilDestroyed cierra el temporizador con el servicio. Un fallo conserva la última fecha recibida.
    timer(500, 500).pipe(
      exhaustMap(() => this.http.get<TimeState>(this.api).pipe(catchError(() => of(undefined)))),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((state) => {
      if (state) {
        this.update(state);
      }
    });
  }

  advance(adminId: number, destination: string) {
    return this.http.post<TimeState>(`${this.api}/advance`, { destination }, { params: { adminId } })
      .pipe(tap((state) => this.update(state)));
  }

  private update(state: TimeState): void {
    ApplicationTimeService.currentDateTime = state.currentDateTime;
    this.stateSubject.next(state);
  }
}
