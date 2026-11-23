import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, map, of } from 'rxjs';
import { CanActivateFn, Router } from '@angular/router';
import { SessionProfile, SessionService } from '../services/session.service';

// Los guards mejoran la navegación, pero sus datos pueden modificarse en el navegador.
// Spring Security sigue siendo responsable de comprobar identidad, roles y propiedad en cada petición.
function requireRole(
  roles: string[],
): CanActivateFn {
  return (_route, state) => {
    const session = inject(SessionService);
    const router = inject(Router);
    const profile: SessionProfile | undefined = session.profile();
    if (!profile) {
      // Tras iniciar sesión se vuelve a la página pedida, con su selección en la URL.
      return router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
    }
    if (!roles.some((role) => profile.roles.includes(role))) {
      return router.parseUrl('/');
    }
    return true;
  };
}

export const clientGuard = requireRole(['CLIENT']);
export const adminGuard = requireRole(
  ['ADMIN'],
);
export const operatorGuard = requireRole(
  ['OPERATOR'],
);
export const workerGuard = requireRole(
  ['JANITOR', 'LABORER'],
);

// Al abrir la página principal, el backend valida la credencial y entrega los roles vigentes.
// Los guards de cada área y la autorización del backend vuelven a proteger las operaciones posteriores.
export const homeRedirectGuard: CanActivateFn = (route) => {
  // El enlace «Ir al hotel» abre la landing pública con la sesión activa.
  if (route.queryParamMap.get('view') === 'hotel') {
    return true;
  }

  const session = inject(SessionService);
  const router = inject(Router);
  const http = inject(HttpClient);
  const token = session.token();
  if (!token) {
    return true;
  }

  return http
    .get<SessionProfile>(`${BACKEND_ORIGIN}/auth/me`)
    .pipe(
      map((profile) => {
        // Una respuesta tardía no debe dirigir con los datos de una sesión que ya cambió.
        if (session.token() !== token) {
          return true;
        }
        if (!session.updateProfile(
          profile,
          token,
        )) {
          return true;
        }
        const current = session.profile();
        if (!current) {
          return true;
        }
        // La prioridad coincide con la elegida al iniciar sesión para cuentas con varios perfiles.
        if (current.roles.includes('ADMIN') && current.adminId !== undefined) {
          return router.parseUrl('/admin');
        }
        if (current.roles.includes('OPERATOR') && current.operatorId !== undefined) {
          return router.parseUrl('/operator');
        }
        if ((current.roles.includes('JANITOR') || current.roles.includes('LABORER')) && current.workerId !== undefined) {
          return router.parseUrl('/worker');
        }
        if (current.roles.includes('CLIENT') && current.clientId !== undefined) {
          return router.parseUrl('/profile');
        }
        return true;
      }),
      // Un 401 lo procesa el interceptor. Si no hay conexión, la landing pública permanece disponible.
      catchError(() => of(true)),
    );
};
