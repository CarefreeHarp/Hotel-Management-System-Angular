import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { translate } from '@jsverse/transloco';
import { Observable, catchError, tap, throwError } from 'rxjs';
import { LoginRequestDTO } from '../models/dto/request/account-request-dto';
import { ClientCreateRequestDTO } from '../models/dto/request/client-request-dto';
import { LoginResponseDTO } from '../models/dto/response/login-response-dto';
import { apiErrorMessage } from '../utils/api-error';
import { ClientService } from './client.service';
import { SessionProfile, SessionService } from './session.service';

@Injectable({
  providedIn: 'root',
})
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly clients = inject(ClientService);
  private readonly session = inject(SessionService);

  /** Envía una sola solicitud para cualquier rol y guarda el JWT devuelto por el servidor. */
  login(
    email: string,
    password: string
  ): Observable<LoginResponseDTO> {
    const credentials: LoginRequestDTO = {
      email: email.trim(),
      password,
    };
    return this
      .http
      .post<LoginResponseDTO>(
        `${BACKEND_ORIGIN}/auth/login`,
        credentials
      )
      .pipe(
        // El backend valida las credenciales antes de devolver el JWT de 20 minutos.
        tap((response) => this.storeToken(response)),
        catchError((error: unknown) => {
          let message = apiErrorMessage(error, 'auth.errors.signInFailed');
          if (error instanceof HttpErrorResponse && error.status === 401) {
            message = translate('auth.errors.invalidClient');
          } else if (error instanceof HttpErrorResponse && error.status === 403) {
            message = translate('emailAccount.unverified');
          }
          return throwError(() => new Error(message));
        })
      );
  }

  /** Guarda el JWT propio entregado después de verificar las credenciales o el token de Google. */
  storeToken(session: LoginResponseDTO): void {
    this.session.start(session);
    // El perfil se recupera con la identidad del JWT para mantener la sesión alineada con el servidor.
    this.http.get<SessionProfile>(`${BACKEND_ORIGIN}/auth/me`).subscribe({
      next: (profile) => this.session.updateProfile(profile, session.token),
      // Si falla la lectura, el perfil del login sigue disponible y el backend protege cada operación.
      error: () => {},
    });
  }

  // Pide la revocación al servidor antes de eliminar la sesión local.
  logout(): Promise<boolean> {
    return this.session.logout();
  }

  // La cuenta eliminada ya no puede autenticar el JWT.
  clearDeletedAccount(): void {
    this.session.clear();
  }

  /** Registra el cliente sin iniciar sesión. La cuenta debe confirmar primero su correo. */
  registerClient(clientData: ClientCreateRequestDTO): Observable<void> {
    return this
      .clients
      .add(clientData);
  }
}
