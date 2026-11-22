import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { SessionService } from '../services/session.service';


// HttpClient entrega cada petición a este interceptor antes de enviarla al servidor.
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const session = inject(SessionService);
  const url = new URL(request.url, window.location.origin);
  // Nunca se envía la credencial a otros orígenes ni a los endpoints que crean la sesión.
  if (url.origin !== BACKEND_ORIGIN || (url.pathname.startsWith('/auth/') && url.pathname !== '/auth/me' && url.pathname !== '/auth/language')) {
    return next(request);
  }
  const token = session.token();
  if (!token) {
    return next(request);
  }
  const authenticatedRequest = request.clone({
    setHeaders: { Authorization: `Bearer ${token}` },
  });
  return next(authenticatedRequest).pipe(
    catchError((error: unknown) => {
      // Una credencial rechazada deja de usarse. Un 403 conserva la sesión porque significa falta de permisos.
      if (error instanceof HttpErrorResponse && error.status === 401) {
        session.rejectToken(token);
      }
      return throwError(() => error);
    }),
  );
};
