import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { AfterViewInit, Component, DestroyRef, ElementRef, NgZone, Output, ViewChild, inject } from '@angular/core';
import { Subject } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslocoPipe, translate } from '@jsverse/transloco';
import { ClientDetailDTO } from '../../models/dto/client-detail-dto';
import { savedLanguage } from '../../utils/language';
import { nationalId, phoneNumber, requiredText } from '../../utils/form-validators';

// Contrato mínimo de la biblioteca oficial: el callback recibe un token firmado, no una contraseña.
interface GoogleIdentity {
  accounts: { id: {
    initialize(config: { client_id: string; callback: (response: { credential: string }) => void }): void;
    renderButton(element: HTMLElement, config: { theme: string; size: string; locale: string }): void;
  } };
}
declare global {
  interface Window { google?: GoogleIdentity }
}

// Se comparte una sola descarga del script entre las visitas a la página de acceso.
let library: Promise<void> | undefined;
function loadGoogle(): Promise<void> {
  if (window.google) return Promise.resolve();
  if (library) return library;
  library = new Promise<void>((resolve, reject) => {
    const script = document.createElement('script');
    script.src = 'https://accounts.google.com/gsi/client';
    script.async = true;
    script.onload = () => resolve();
    script.onerror = () => {
      script.remove();
      library = undefined;
      reject(new Error('Google Identity Services unavailable'));
    };
    document.head.appendChild(script);
  });
  return library;
}

/** Acceso de clientes con Google y formulario para los datos que Google no entrega. */
@Component({
  selector: 'app-google-sign-in',
  imports: [ReactiveFormsModule, TranslocoPipe],
  templateUrl: './google-sign-in.component.html',
  styleUrl: './google-sign-in.component.scss',
})
export class GoogleSignInComponent implements AfterViewInit {
  // Avisa al portal para ocultar el acceso tradicional mientras se usa la identidad de Google.
  private readonly activeSubject = new Subject<boolean>();
  @Output() readonly googleActive = this.activeSubject.asObservable();
  @ViewChild('googleButton', { static: true }) private button!: ElementRef<HTMLElement>;
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly zone = inject(NgZone);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly url = 'http://localhost:8080/auth/google';
  // El token solo vive en memoria durante este formulario; no se guarda en localStorage ni en la URL.
  private credential = '';
  // Angular 19 no expone destroyed en DestroyRef; esta bandera ignora callbacks tardíos.
  private destroyed = false;
  busy = false;
  needsProfile = false;
  message = '';
  readonly profile = this.fb.group({
    name: ['', [requiredText, Validators.maxLength(60)]],
    lastName: ['', [requiredText, Validators.maxLength(60)]],
    nationalId: ['', [requiredText, nationalId]],
    phone: ['', [requiredText, phoneNumber]],
  });

  constructor() {
    // Al abandonar la pantalla se borra el token pendiente y se ignoran respuestas externas tardías.
    this.destroyRef.onDestroy(() => {
      this.destroyed = true;
      this.credential = '';
      this.activeSubject.complete();
    });
  }

  ngAfterViewInit(): void {
    // El backend es la única fuente del ID público: evita configurar IDs diferentes en cada aplicación.
    this.http.get<{ clientId: string }>(`${this.url}/config`)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: ({ clientId }) => {
          if (!clientId) {
            this.message = translate('googleAuth.unavailable');
            return;
          }
          void loadGoogle().then(() => {
            if (this.destroyed) return;
            // Google ejecuta callbacks externos; NgZone permite actualizar el formulario en Angular.
            window.google?.accounts.id.initialize({ client_id: clientId,
              callback: ({ credential }) => this.zone.run(() => {
                if (this.destroyed || this.busy) return;
                this.credential = credential;
                this.activeSubject.next(true);
                this.needsProfile = false;
                this.profile.reset();
                this.authenticate(false);
              }),
            });
            window.google?.accounts.id.renderButton(this.button.nativeElement,
              { theme: 'outline', size: 'large', locale: savedLanguage().code });
          }).catch(() => this.zone.run(() => {
            if (!this.destroyed) this.message = translate('googleAuth.error');
          }));
        },
        error: () => { this.message = translate('googleAuth.error'); },
      });
  }

  completeProfile(): void {
    // La validación local evita envíos incompletos; el servidor vuelve a validar los datos recibidos.
    this.profile.markAllAsTouched();
    if (this.profile.invalid || this.busy) return;
    this.authenticate(true);
  }

  cancelGoogle(): void {
    // Cancelar borra el token en memoria y vuelve a mostrar los formularios normales.
    if (this.busy) return;
    this.credential = '';
    this.needsProfile = false;
    this.profile.reset();
    this.message = '';
    this.activeSubject.next(false);
  }

  private authenticate(complete: boolean): void {
    this.busy = true;
    this.message = '';
    const payload = { credential: this.credential, ...(complete ? this.profile.getRawValue() : {}) };
    this.http.post<ClientDetailDTO>(this.url, payload)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (client) => {
          this.credential = '';
          // Conserva la navegación al perfil usada por el acceso tradicional del proyecto.
          void this.router.navigate(['/profile'], { queryParams: { auth: client.clientId } });
        },
        error: (error: HttpErrorResponse) => {
          this.busy = false;
          if (error.status === 428) {
            this.loadProfile();
          } else {
            // Si aún no hay registro complementario, permite volver al acceso tradicional tras un error.
            if (!this.needsProfile) this.activeSubject.next(false);
            // Los mensajes traducidos no exponen el token ni detalles internos de Google.
            this.message = translate(error.status === 409 ? 'googleAuth.conflict'
              : error.status === 400 ? 'googleAuth.invalidProfile' : 'googleAuth.error');
          }
        },
      });
  }

  private loadProfile(): void {
    // El servidor verifica el token antes de devolver datos; no se decodifica un JWT sin verificar en el navegador.
    this.busy = true;
    this.http.post<{ name: string; lastName: string; email: string }>(`${this.url}/profile`,
      { credential: this.credential }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (google) => {
          // Se conservan los campos editables para corregir el nombre o completar apellidos ausentes.
          this.profile.patchValue({ name: google.name, lastName: google.lastName });
          this.needsProfile = true;
          this.busy = false;
        },
        error: () => {
          this.busy = false;
          this.activeSubject.next(false);
          this.message = translate('googleAuth.error');
        },
      });
  }
}
