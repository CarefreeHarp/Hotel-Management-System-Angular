import { defer, distinctUntilChanged, EMPTY, fromEvent, map, Observable, startWith, switchMap, timer } from 'rxjs';

/**
 * Turnos de consulta: uno inmediato y luego uno cada `interval` ms mientras la pestaña está visible.
 * Oculta (minimizada o detrás de otra pestaña) no consulta; al volver consulta en el acto. defer lee
 * la visibilidad al suscribirse, no al crear el observable. Lo usan la campana (3 s) y el chat (2 s).
 */
export function visibleTicks(document: Document, interval: number): Observable<number> {
  return defer(() => fromEvent(document, 'visibilitychange').pipe(
    map(() => document.visibilityState === 'visible'),
    startWith(document.visibilityState === 'visible'),
    distinctUntilChanged(),
    switchMap((visible) => visible ? timer(0, interval) : EMPTY),
  ));
}
