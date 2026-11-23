import { UrlMatchResult, UrlSegment } from '@angular/router';

/**
 * Una sola ruta para /admin/messages y /admin/messages/:operatorId. Con dos rutas Angular destruiría
 * la página al elegir otro operario; así la reutiliza, la lista no parpadea y solo cambia la conversación.
 * Vive fuera de la página para que app.routes no la incluya en el paquete inicial.
 */
export function staffChatMatcher(segments: UrlSegment[]): UrlMatchResult | null {
  if (segments[0]?.path !== 'messages' || segments.length > 2) {
    return null;
  }
  const operator = segments[1];
  return { consumed: segments, posParams: operator ? { operatorId: operator } : {} };
}
