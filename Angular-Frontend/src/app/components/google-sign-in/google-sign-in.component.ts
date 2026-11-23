import { BACKEND_ORIGIN } from '../../config/backend-origin';
import { syncAccountLanguage } from '../../utils/language';
import { GoogleLoginRequestDTO, GoogleProfileRequestDTO } from '../../models/dto/request/account-request-dto';
import { GoogleConfigDTO, GoogleProfileDTO } from '../../models/dto/response/account-response-dto';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { AfterViewInit, Component, DestroyRef, ElementRef, Input, NgZone, Output, ViewChild, inject } from '@angular/core';
import { Subject } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslocoPipe, translate } from '@jsverse/transloco';
import { LoginResponseDTO } from '../../models/dto/response/login-response-dto';
import { AuthService } from '../../services/auth.service';
import { savedLanguage } from '../../utils/language';
import { nationalId, phoneNumber, requiredText } from '../../utils/form-validators';
import { birthdayPayload } from '../../utils/birthday';
import { UNKNOWN_COUNTRY } from '../../utils/countries';
import { BirthdayFieldsComponent } from '../birthday-fields/birthday-fields.component';
import { ButtonComponent } from '../button/button.component';
import { CountryFieldComponent } from '../country-field/country-field.component';

// Contrato mínimo de la biblioteca oficial: el callback recibe un token firmado, no una contraseña.
interface GoogleIdentity {
  accounts: {
    id: {
      initialize(config: {
        client_id: string;
        callback: (response: { credential: string }) => void
      }): void;
      renderButton(
        element: HTMLElement,
        config: {
          theme: string;
          size: string;
          shape: string;
          text: string;
          width: number;
          locale: string
        }
      ): void;
    }
  };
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
    document
      .head
      .appendChild(script);
  });
  return library;
}

/** Acceso de clientes con Google y formulario para los datos que Google no entrega. */
@Component({
  selector: 'app-google-sign-in',
  imports: [
    ReactiveFormsModule,
    TranslocoPipe,
    BirthdayFieldsComponent,
    ButtonComponent,
    CountryFieldComponent,
  ],
  templateUrl: './google-sign-in.component.html',
  styleUrl: './google-sign-in.component.scss',
})
export class GoogleSignInComponent implements AfterViewInit {
  // Avisa al portal para ocultar el acceso tradicional mientras se usa la identidad de Google.
  private readonly activeSubject = new Subject<boolean>();
  @Output() readonly googleActive = this
    .activeSubject
    .asObservable();
  @ViewChild('googleButton', { static: true }) private button!: ElementRef<HTMLElement>;
  // Ruta interna validada por la página de acceso. Sin ella, la cuenta nueva o vinculada va a su perfil.
  @Input() returnUrl: string | undefined;
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly zone = inject(NgZone);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly url = `${BACKEND_ORIGIN}/auth/google`;
  // La credencial de Google solo vive en memoria. El JWT propio se guarda después de verificarla.
  private credential = '';
  // Angular 19 no expone destroyed en DestroyRef. Esta bandera ignora callbacks tardíos.
  private destroyed = false;
  busy = false;
  needsProfile = false;
  message = '';
  readonly profile = this
    .fb
    .group({
    name: ['', [requiredText, Validators.maxLength(60)]],
    lastName: ['', [requiredText, Validators.maxLength(60)]],
    nationalId: ['', [requiredText, nationalId]],
    phone: ['', [requiredText, phoneNumber]],
    // Cumpleaños opcional de la cuenta nueva, igual que en el registro con correo.
    birthdayMonth: [''],
    birthdayDay: [''],
    // País de origen opcional: viaja con los demás datos del perfil.
    countryCode: [UNKNOWN_COUNTRY],
  });

  constructor() {
    // Al abandonar la pantalla se borra el token pendiente y se ignoran respuestas externas tardías.
    this
      .destroyRef
      .onDestroy(() => {
      this.destroyed = true;
      this.credential = '';
      this
        .activeSubject
        .complete();
    });
  }

  ngAfterViewInit(): void {
    // El backend es la única fuente del ID público: evita configurar IDs diferentes en cada aplicación.
    this
      .http
      .get<GoogleConfigDTO>(`${this.url}/config`)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ clientId }) => {
          if (!clientId) {
            this.message = translate('googleAuth.unavailable');
            return;
          }
          void loadGoogle()
            .then(() => {
            if (this.destroyed) return;
            // Google ejecuta callbacks externos. NgZone permite actualizar el formulario en Angular.
            window
              .google
              ?.accounts
              .id
              .initialize({
              client_id: clientId,
              callback: ({ credential }) => this
                .zone
                .run(() => {
                if (this.destroyed || this.busy) return;
                this.credential = credential;
                this
                  .activeSubject
                  .next(true);
                this.needsProfile = false;
                this
                  .profile
                  .reset();
                this.authenticate(false);
              }),
            });
            window
              .google
              ?.accounts
              .id
              .renderButton(
              this
                .button
                .nativeElement,
              {
                theme: 'filled_black',
                size: 'large',
                shape: 'pill',
                text: 'signin_with',
                width: Math.min(this.button.nativeElement.clientWidth, 400),
                locale: savedLanguage().code
              }
            );
          })
            .catch(() => this
            .zone
            .run(() => {
            if (!this.destroyed) this.message = translate('googleAuth.error');
          }));
        },
        error: () => { this.message = translate('googleAuth.error'); },
      });
  }

  completeProfile(): void {
    // La validación local evita envíos incompletos. El servidor vuelve a validar los datos recibidos.
    this
      .profile
      .markAllAsTouched();
    if (this
      .profile
      .invalid || this.busy) return;
    this.authenticate(true);
  }

  cancelGoogle(): void {
    // Cancelar borra el token en memoria y vuelve a mostrar los formularios normales.
    if (this.busy) return;
    this.credential = '';
    this.needsProfile = false;
    this
      .profile
      .reset();
    this.message = '';
    this
      .activeSubject
      .next(false);
  }

  private authenticate(complete: boolean): void {
    this.busy = true;
    this.message = '';
    // La credencial de Google se envía al backend para verificarla. Los datos de perfil solo se agregan si hacen falta.
    const { birthdayMonth, birthdayDay, ...profile } = this
      .profile
      .getRawValue();
    const payload: GoogleLoginRequestDTO = {
      credential: this.credential,
      ...(complete ? { ...profile, ...birthdayPayload(birthdayMonth, birthdayDay) } : {})
    };
    this
      .http
      .post<LoginResponseDTO>(
      this.url,
      payload
    )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (session) => {
          // Se descarta la credencial temporal de Google y se guarda el JWT propio devuelto por el backend.
          this.credential = '';
          this
            .auth
            .storeToken(session);
          // El interceptor enviará el JWT propio al backend en las peticiones posteriores.
          // Si venía de una página protegida (por ejemplo, su selección en /book-now), vuelve a ella.
          const destination = this.returnUrl ?? '/profile';
          if (syncAccountLanguage(session.preferredLanguage)) {
            window.location.assign(destination);
          } else {
            void this.router.navigateByUrl(destination);
          }
        },
        error: (error: HttpErrorResponse) => {
          this.busy = false;
          if (error.status === 428) {
            // Google identificó una cuenta nueva, pero faltan los datos que exige el registro del hotel.
            this.loadProfile();
          } else {
            // Si aún no hay registro complementario, permite volver al acceso tradicional tras un error.
            if (!this.needsProfile) this
              .activeSubject
              .next(false);
            // Los mensajes traducidos no exponen el token ni detalles internos de Google.
            this.message = translate(error.status === 409 ? 'googleAuth.conflict'
              : error.status === 400 ? 'googleAuth.invalidProfile' : 'googleAuth.error');
          }
        },
      });
  }

  private loadProfile(): void {
    // El servidor verifica el token antes de devolver datos. El navegador no lo decodifica sin verificar.
    this.busy = true;
    const payload: GoogleProfileRequestDTO = { credential: this.credential };
    this
      .http
      .post<GoogleProfileDTO>(
      `${this.url}/profile`,
      payload
    )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
      next: (google) => {
        // Se conservan los campos editables para corregir el nombre o completar apellidos ausentes.
        this
          .profile
          .patchValue({
          name: google.name,
          lastName: google.lastName
        });
        this.needsProfile = true;
        this.busy = false;
      },
      error: () => {
        this.busy = false;
        this
          .activeSubject
          .next(false);
        this.message = translate('googleAuth.error');
      },
    });
  }
}
