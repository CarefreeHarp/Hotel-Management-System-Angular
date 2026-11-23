import { syncAccountLanguage } from '../../utils/language';
import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  FormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslocoPipe, translate } from '@jsverse/transloco';
import { EMPTY, Observable, Subject, catchError, concatMap, exhaustMap, tap, timer } from 'rxjs';
import { ButtonComponent } from '../../components/button/button.component';
import { FooterComponent } from '../../components/footer/footer.component';
import { FormFieldComponent } from '../../components/form-field/form-field.component';
import { BirthdayFieldsComponent } from '../../components/birthday-fields/birthday-fields.component';
import { CountryFieldComponent } from '../../components/country-field/country-field.component';
import { birthdayPayload } from '../../utils/birthday';
import { UNKNOWN_COUNTRY } from '../../utils/countries';
import { safeReturnUrl } from '../../utils/return-url';
import { HeaderComponent } from '../../components/header/header.component';
// Componente independiente para el acceso con Google y el registro complementario.
import { GoogleSignInComponent } from '../../components/google-sign-in/google-sign-in.component';
import { AuthService } from '../../services/auth.service';
import { LoginResponseDTO } from '../../models/dto/response/login-response-dto';
import {
  apiErrorMessage,
  clearApiErrors,
  showApiErrors,
} from '../../utils/api-error';
import { CLIENT_MESSAGES, LOGIN_MESSAGES } from '../../utils/form-messages';
import {
  emailAddress,
  nationalId,
  phoneNumber,
  photoUrl,
  requiredText,
} from '../../utils/form-validators';

/** Coordina los formularios de acceso y registro. AuthService verifica las credenciales. */
@Component({
  selector: 'app-auth-page',
  imports: [
    NgTemplateOutlet,
    GoogleSignInComponent,
    ReactiveFormsModule,
    RouterLink,
    HeaderComponent,
    FooterComponent,
    FormFieldComponent,
    BirthdayFieldsComponent,
    CountryFieldComponent,
    ButtonComponent,
    TranslocoPipe,
  ],
  templateUrl: './auth-page.component.html',
  styleUrl: './auth-page.component.scss',
})
export class AuthPageComponent implements OnInit {

  private readonly submitSubject = new Subject<'login' | 'client-register'>();
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly destroyRef = inject(DestroyRef);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  protected readonly authService = inject(AuthService);

  authMode: 'login' | 'register' = 'login';
  // Solo oculta los formularios tradicionales cuando hay un acceso Google en curso.
  googleActive = false;

  // Los formularios de acceso y registro conservan valores de texto no nulos.
  readonly loginForm = this
    .fb
    .group({
    email: ['', [requiredText, emailAddress, Validators.maxLength(100)]],
    password: ['', [Validators.required]],
  });

  readonly clientRegisterForm = this
    .fb
    .group({
    name: ['', [requiredText, Validators.maxLength(60)]],
    lastName: ['', [requiredText, Validators.maxLength(60)]],
    nationalId: ['', [requiredText, nationalId]],
    phone: ['', [requiredText, phoneNumber]],
    email: ['', [requiredText, Validators.maxLength(100), emailAddress]],
    password: [
      '',
      [
        Validators.required,
        Validators.minLength(8),
        Validators.maxLength(255),
      ],
    ],
    profilePhoto: ['', [Validators.maxLength(500), photoUrl]],
    // Cumpleaños opcional. BirthdayFieldsComponent agrega la regla "los dos o ninguno".
    birthdayMonth: [''],
    birthdayDay: [''],
    // País de origen opcional: empieza en «sin informar».
    countryCode: [UNKNOWN_COUNTRY],
  });

  loginSubmitted = false;
  clientRegisterSubmitted = false;
  returnUrl: string | undefined;

  isLoading = false;
  errorMessage = '';
  successMessage = '';
  protected readonly loginMessages = LOGIN_MESSAGES;
  protected readonly clientMessages = CLIENT_MESSAGES;

  constructor() {
    // Un solo flujo evita enviar dos formularios a la vez. Cada error se resuelve dentro de su petición.
    this
      .submitSubject
      .pipe(
      exhaustMap((action) => {
        if (action === 'login') {
          return this.login();
        }
        return this.registerClient();
      }),
      takeUntilDestroyed(),
    )
      .subscribe();
  }

  ngOnInit(): void {
    this
      .route
      .queryParamMap
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((params) => {
        // Página pedida antes de iniciar sesión, por ejemplo la selección del asistente de reservas.
        this.returnUrl = safeReturnUrl(params.get('returnUrl'));
        const modeParam = params.get('mode');

        if (modeParam === 'register') {
          this.authMode = 'register';
        } else if (modeParam === 'login') {
          this.authMode = 'login';
        }
      });
  }

  setAuthMode(mode: 'login' | 'register'): void {
    this.authMode = mode;
    this.errorMessage = '';
    this.successMessage = '';
  }

  onGoogleActive(active: boolean): void {
    // Elimina avisos anteriores para no mezclar el acceso tradicional con el de Google.
    this.googleActive = active;
    this.errorMessage = '';
    this.successMessage = '';
  }

  submitLogin(): void {
    this
      .submitSubject
      .next('login');
  }

  private login(): Observable<unknown> {
    this.loginSubmitted = true;
    this.errorMessage = '';
    this.successMessage = '';

    if (this
      .loginForm
      .invalid) {
      return EMPTY;
    }

    const { email, password } = this
      .loginForm
      .getRawValue();
    return this.authenticate(
      email,
      password
    );
  }

  submitClientRegister(): void {
    this
      .submitSubject
      .next('client-register');
  }

  private registerClient(): Observable<unknown> {
    this.clientRegisterSubmitted = true;
    this.errorMessage = '';
    this.successMessage = '';
    clearApiErrors(this.clientRegisterForm);

    if (this
      .clientRegisterForm
      .invalid) {
      return EMPTY;
    }

    this.isLoading = true;
    const registration = this
      .clientRegisterForm
      .getRawValue();

    const profilePhoto = registration
      .profilePhoto
      .trim();
    const payload = {
      name: registration
        .name
        .trim(),
      lastName: registration
        .lastName
        .trim(),
      nationalId: registration
        .nationalId
        .trim(),
      phone: registration
        .phone
        .trim(),
      email: registration
        .email
        .trim(),
      password: registration.password,
      ...(profilePhoto ? { profilePhoto } : {}),
      ...birthdayPayload(registration.birthdayMonth, registration.birthdayDay),
      countryCode: registration.countryCode,
    };

    return this
      .authService
      .registerClient(payload)
      .pipe(
      tap(() => {
        this.isLoading = false;
        this.authMode = 'login';
        this
          .loginForm
          .patchValue({ email: payload.email, password: '' });
        this.successMessage = translate('emailAccount.registered');
      }),
      catchError((err: unknown) => {
        this.isLoading = false;
        this.errorMessage =
          err instanceof HttpErrorResponse
            ? showApiErrors(this.clientRegisterForm, err) ||
            translate('auth.errors.checkFields')
            : apiErrorMessage(err, 'auth.errors.registrationFailed');

        return EMPTY;
      }),
    );
  }

  /** Envía las credenciales y muestra el resultado antes de navegar según los roles. */
  private authenticate(
    email: string,
    password: string
  ): Observable<unknown> {
    this.isLoading = true;
    return this
      .authService
      .login(
        email,
        password
      )
      .pipe(
        tap((session) => {
          this.isLoading = false;
          this.successMessage = translate(
            'auth.success.client',
            { name: session.name }
          );
        }),
        // La espera se cancela al destruir la página mediante la suscripción del formulario.
        concatMap((session) => timer(800)
          .pipe(tap(() => this.navigateAfterLogin(session)))),
        catchError((error: Error) => {
          this.isLoading = false;
          this.errorMessage = error.message || translate('auth.errors.signInFailed');
          return EMPTY;
        })
      );
  }

  /** La navegación usa los perfiles devueltos, sin tratar sus identificadores como autenticación. */
  private navigateAfterLogin(session: LoginResponseDTO): void {
    let destination = '/profile';
    if (session.roles.includes('ADMIN') && session.adminId !== undefined) {
      destination = '/admin';
    } else if (session.roles.includes('OPERATOR') && session.operatorId !== undefined) {
      destination = '/operator';
    } else if ((session.roles.includes('JANITOR') || session.roles.includes('LABORER')) && session.workerId !== undefined) {
      destination = '/worker';
    }
    // Si venía de una página protegida, vuelve a ella; su guard decide si el rol puede verla.
    destination = this.returnUrl ?? destination;
    // La recarga vuelve a crear los proveedores de idioma y formato con la preferencia de la cuenta.
    if (syncAccountLanguage(session.preferredLanguage)) {
      window.location.assign(destination);
    } else {
      void this.router.navigateByUrl(destination);
    }
  }

  fillDemoClient(): void {
    this.authMode = 'login';
    this
      .loginForm
      .patchValue({
      email: 'emma.thompson@example.com',
      password: 'Emma2026!',
    });
  }

  fillDemoAdmin(): void {
    this
      .loginForm
      .patchValue({
      email: 'admin1@atlansuites.com',
      password: 'Admin2026!',
    });
  }

  fillDemoOperator(): void {
    this
      .loginForm
      .patchValue({
      email: 'operator1@atlansuites.com',
      password: 'Operator2026!',
    });
  }

  fillDemoJanitor(): void {
    this
      .loginForm
      .patchValue({
      email: 'janitor1@atlansuites.com',
      password: 'Janitor2026!',
    });
  }

  fillDemoLaborer(): void {
    this
      .loginForm
      .patchValue({
      email: 'laborer1@atlansuites.com',
      password: 'Laborer2026!',
    });
  }
}
