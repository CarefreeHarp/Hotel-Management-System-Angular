import { BACKEND_ORIGIN } from '../config/backend-origin';
import { Injectable, inject } from '@angular/core';
import { HttpBackend, HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { BehaviorSubject, firstValueFrom, timeout } from 'rxjs';
import { LoginResponseDTO } from '../models/dto/response/login-response-dto';

// Estos datos solo orientan la interfaz. El servidor valida el JWT y determina los permisos reales.
export interface SessionProfile {
  name: string;
  roles: string[];
  clientId?: number;
  adminId?: number;
  operatorId?: number;
  workerId?: number;
}

const TOKEN_KEY = 'accessToken';
const PROFILE_KEY = 'authProfile';

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function readProfile(value: unknown): SessionProfile | undefined {
  if (!isRecord(value) || typeof value['name'] !== 'string' || !Array.isArray(value['roles']) ||
      !value['roles'].every((role: unknown) => typeof role === 'string')) {
    return undefined;
  }
  const profile: SessionProfile = {
    name: value['name'],
    roles: value['roles'].filter((role: unknown): role is string => typeof role === 'string'),
  };
  for (const key of ['clientId', 'adminId', 'operatorId', 'workerId'] as const) {
    const id = value[key];
    if (id !== undefined && id !== null && (typeof id !== 'number' || !Number.isSafeInteger(id) || id <= 0)) {
      return undefined;
    }
    if (typeof id === 'number') {
      profile[key] = id;
    }
  }
  return profile;
}

function expirationTime(token: string): number | undefined {
  try {
    // El payload es Base64URL, no está cifrado. Leer exp aquí no verifica la firma del token.
    const payload = token.split('.')[1];
    if (!payload) {
      return undefined;
    }
    const decoded: unknown = JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/')));
    if (!isRecord(decoded) || typeof decoded['exp'] !== 'number' || !Number.isFinite(decoded['exp'])) {
      return undefined;
    }
    return decoded['exp'] * 1000;
  } catch {
    return undefined;
  }
}

@Injectable({ providedIn: 'root' })
export class SessionService {
  private readonly router = inject(Router);
  // HttpBackend evita que la renovación entre de nuevo en el interceptor.
  private readonly http = new HttpClient(inject(HttpBackend));
  private renewalInFlight: Promise<void> | undefined;
  private signingOut = false;
  private readonly profileSubject = new BehaviorSubject<SessionProfile | undefined>(undefined);
  readonly profile$ = this.profileSubject.asObservable();
  private expirationTimer: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    this.restore();
    // localStorage es compartido entre pestañas. Una sesión cambiada en otra pestaña también actualiza esta interfaz.
    window.addEventListener('storage', (event) => {
      if (event.key === TOKEN_KEY || event.key === PROFILE_KEY || event.key === null) {
        const wasSignedIn = this.profileSubject.value !== undefined;
        this.restoreFromStorageEvent();
        if (wasSignedIn && !this.profileSubject.value) {
          this.redirectFromPrivatePage();
        }
      }
    });
  }

  // Conserva el token y los datos mínimos de navegación después de cualquiera de los dos accesos.
  start(response: LoginResponseDTO): void {
    const profile = readProfile(response);
    const expiration = expirationTime(response.token);
    if (!profile || expiration === undefined || expiration <= Date.now()) {
      this.clear();
      throw new Error('La respuesta de autenticación no contiene una sesión válida.');
    }
    // setItem guarda texto persistente en el navegador. El perfil no contiene contraseñas ni el token de Google.
    localStorage.setItem(PROFILE_KEY, JSON.stringify(profile));
    localStorage.setItem(TOKEN_KEY, response.token);
    this.profileSubject.next(profile);
    this.scheduleExpiration(expiration);
  }

  // Una respuesta anterior no debe sustituir el perfil de una sesión iniciada después.
  updateProfile(
    value: unknown,
    token: string,
  ): boolean {
    if (localStorage.getItem(TOKEN_KEY) !== token) {
      return false;
    }
    const profile = readProfile(value);
    if (!profile) {
      return false;
    }
    localStorage.setItem(PROFILE_KEY, JSON.stringify(profile));
    this.profileSubject.next(profile);
    return true;
  }

  // Devuelve el token solo mientras la fecha exp del JWT no haya pasado en el reloj del navegador.
  token(): string | undefined {
    const token = localStorage.getItem(TOKEN_KEY);
    // Otra pestaña puede guardar el token antes de que llegue el evento que restaura
    // el perfil en memoria. No se debe borrar la sesión compartida durante esa espera.
    if (!token || !this.profileSubject.value) {
      return undefined;
    }
    const expiration = expirationTime(token);
    if (expiration === undefined || expiration <= Date.now()) {
      this.expire();
      return undefined;
    }
    return token;
  }

  profile(): SessionProfile | undefined {
    return this.token() ? this.profileSubject.value : undefined;
  }

  clientId(): number | undefined {
    return this.profile()?.clientId;
  }

  // Elimina la sesión local cuando el servidor confirma la revocación o el token ya no sirve.
  clear(): void {
    if (this.expirationTimer !== undefined) {
      clearTimeout(this.expirationTimer);
      this.expirationTimer = undefined;
    }
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(PROFILE_KEY);
    this.profileSubject.next(undefined);
  }

  // Un 401 de una petición anterior no debe cerrar una sesión nueva iniciada mientras tanto.
  rejectToken(token: string): void {
    if (this.renewalInFlight) {
      // Una petición antigua puede fallar mientras se sustituye el token.
      void this.renewalInFlight.then(() => {
        if (localStorage.getItem(TOKEN_KEY) === token) {
          this.expire();
        }
      });
      return;
    }
    if (localStorage.getItem(TOKEN_KEY) === token) {
      this.expire();
    }
  }

  // Si falla la red se conserva la sesión para que el usuario pueda reintentar el cierre.
  async logout(): Promise<boolean> {
    this.signingOut = true;
    try {
      if (this.renewalInFlight) {
        await this.renewalInFlight;
      }
      return await this.withSessionLock(async () => {
        const token = this.token();
        if (!token) {
          this.clear();
          return true;
        }
        try {
          await firstValueFrom(this.http.post<void>(
            `${BACKEND_ORIGIN}/auth/logout`,
            null,
            { headers: { Authorization: `Bearer ${token}` } },
          ).pipe(timeout(4000)));
        } catch (error: unknown) {
          if (!(error instanceof HttpErrorResponse) || error.status !== 401) {
            return false;
          }
        }
        this.clear();
        return true;
      });
    } finally {
      this.signingOut = false;
      const token = localStorage.getItem(TOKEN_KEY);
      const expiration = token ? expirationTime(token) : undefined;
      if (expiration !== undefined && expiration > Date.now()) {
        this.scheduleExpiration(expiration);
      }
    }
  }

  // Web Locks serializa renovación y cierre entre pestañas que comparten localStorage.
  private async withSessionLock<T>(action: () => Promise<T>): Promise<T> {
    if (navigator.locks) {
      return navigator.locks.request('atlan-jwt-session', action);
    }
    return action();
  }

  private restore(): void {
    const token = localStorage.getItem(TOKEN_KEY);
    const storedProfile = localStorage.getItem(PROFILE_KEY);
    let profile: SessionProfile | undefined;
    try {
      profile = storedProfile ? readProfile(JSON.parse(storedProfile)) : undefined;
    } catch {
      profile = undefined;
    }
    const expiration = token ? expirationTime(token) : undefined;
    if (!profile || expiration === undefined || expiration <= Date.now()) {
      this.clear();
      return;
    }
    this.profileSubject.next(profile);
    this.scheduleExpiration(expiration);
  }

  // Las dos claves se escriben por separado. Una pestaña no debe borrar una sesión
  // que otra todavía está guardando, ni redirigir durante ese estado intermedio.
  private restoreFromStorageEvent(): void {
    const token = localStorage.getItem(TOKEN_KEY);
    const storedProfile = localStorage.getItem(PROFILE_KEY);
    if ((token === null) !== (storedProfile === null)) {
      return;
    }
    if (token === null && storedProfile === null) {
      if (this.expirationTimer !== undefined) {
        clearTimeout(this.expirationTimer);
        this.expirationTimer = undefined;
      }
      this.profileSubject.next(undefined);
      return;
    }
    // La restauración ordinaria elimina datos inválidos. Aquí solo se acepta una
    // sesión completa para no modificar el almacenamiento de la otra pestaña.
    let profile: SessionProfile | undefined;
    try {
      profile = storedProfile ? readProfile(JSON.parse(storedProfile)) : undefined;
    } catch {
      profile = undefined;
    }
    const expiration = token ? expirationTime(token) : undefined;
    if (!profile || expiration === undefined || expiration <= Date.now()) {
      return;
    }
    this.profileSubject.next(profile);
    this.scheduleExpiration(expiration);
  }

  private scheduleExpiration(expiration: number): void {
    if (this.expirationTimer !== undefined) {
      clearTimeout(this.expirationTimer);
    }
    // Se intenta renovar diez segundos antes. Una pestaña suspendida puede despertar tarde.
    const delay = Math.max(0, expiration - Date.now() - 10000);
    this.expirationTimer = setTimeout(() => this.beginRenewal(), delay);
  }

  private beginRenewal(): void {
    if (this.signingOut) {
      return;
    }
    this.renewalInFlight = this.withSessionLock(() => this.renew())
      .finally(() => { this.renewalInFlight = undefined; });
  }

  private async renew(): Promise<void> {
    const token = this.token();
    if (!token || this.signingOut) {
      return;
    }
    const expiration = expirationTime(token);
    if (expiration === undefined) {
      this.expire();
      return;
    }
    // Otra pestaña pudo renovar mientras esperábamos el bloqueo.
    if (expiration - Date.now() > 10000) {
      this.scheduleExpiration(expiration);
      return;
    }
    try {
      const result = await firstValueFrom(this.http.post<{ token: string }>(
        `${BACKEND_ORIGIN}/auth/renew`,
        null,
        { headers: { Authorization: `Bearer ${token}` } },
      ).pipe(timeout(4000)));
      if (localStorage.getItem(TOKEN_KEY) !== token) {
        return;
      }
      const newExpiration = expirationTime(result.token);
      if (newExpiration === undefined || newExpiration <= Date.now()) {
        this.expire();
        return;
      }
      localStorage.setItem(TOKEN_KEY, result.token);
      this.scheduleExpiration(newExpiration);
    } catch (error: unknown) {
      if (localStorage.getItem(TOKEN_KEY) !== token) {
        return;
      }
      if ((error instanceof HttpErrorResponse && error.status === 401) || expiration <= Date.now()) {
        this.expire();
        return;
      }
      // Los fallos temporales se reintentan mientras el JWT siga vigente.
      this.expirationTimer = setTimeout(() => this.beginRenewal(), Math.min(1000, expiration - Date.now()));
    }
  }

  private expire(): void {
    this.clear();
    this.redirectFromPrivatePage();
  }

  private redirectFromPrivatePage(): void {
    // Solo se interrumpe la navegación privada. Los catálogos públicos siguen disponibles sin sesión.
    if (/^\/(profile|atlan-plus|book-now|reservation|admin|operator|worker)(\/|\?|$)/.test(this.router.url)) {
      void this.router.navigate(['/login']);
    }
  }
}
