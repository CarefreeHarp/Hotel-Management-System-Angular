import { BACKEND_ORIGIN } from '../../config/backend-origin';
import { EmailRequestDTO, VerificationRequestDTO, PasswordResetRequestDTO } from '../../models/dto/request/account-request-dto';
import { EmailConfigDTO } from '../../models/dto/response/account-response-dto';
import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslocoPipe, translate } from '@jsverse/transloco';
import { HeaderComponent } from '../../components/header/header.component';
import { FooterComponent } from '../../components/footer/footer.component';
import { emailAddress, requiredText } from '../../utils/form-validators';

/** Recupera cuentas y confirma enlaces únicamente después de una acción explícita del usuario. */
@Component({
  selector: 'app-account-email',
  imports: [ReactiveFormsModule, TranslocoPipe, RouterLink, HeaderComponent, FooterComponent],
  templateUrl: './account-email.component.html',
  styleUrl: './account-email.component.scss',
})
export class AccountEmailComponent {
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute);
  private readonly destroy = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly url = `${BACKEND_ORIGIN}/account-email`;
  private token = '';
  mode: 'forgot' | 'resend' | 'reset' | 'verify' = 'forgot';
  passwordVisible = false;
  confirmationVisible = false;
  enabled = false;
  checked = false;
  busy = false;
  done = false;
  message = '';
  readonly form = this
    .fb
    .group({
    email: ['', [requiredText, emailAddress, Validators.maxLength(100)]],
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(255)]],
    confirm: ['', Validators.required],
  });

  constructor() {
    this
      .route
      .queryParamMap
      .pipe(takeUntilDestroyed())
      .subscribe(params => {
      const mode = params.get('mode');
      this.mode = mode === 'resend' || mode === 'reset' || mode === 'verify' ? mode : 'forgot';
      this.token = params.get('token') ?? '';
      this.done = false;
      this.message = '';
      // Elimina el token de la barra y del historial actual sin enviarlo a rutas externas.
      if (this.token) history.replaceState(history.state, '', location.pathname + '?mode=' + this.mode);
    });
    this
      .http
      .get<EmailConfigDTO>(`${this.url}/config`)
      .pipe(takeUntilDestroyed())
      .subscribe({
      next: config => { this.enabled = config.enabled; this.checked = true; },
      error: () => { this.checked = true; this.message = translate('emailAccount.error'); },
    });
    this
      .destroy
      .onDestroy(() => { this.token = ''; });
  }

  submit(): void {
    if (this.busy || this.done) return;
    const requesting = this.mode === 'forgot' || this.mode === 'resend';
    if (requesting && (!this.enabled || this
      .form
      .controls
      .email
      .invalid)) return;
    if (this.mode === 'reset' && (this
      .form
      .controls
      .password
      .invalid || this
      .form
      .controls
      .confirm
      .invalid)) return;
    if (this.mode === 'reset' && this
      .form
      .controls
      .password
      .value !== this
      .form
      .controls
      .confirm
      .value) {
      this.message = translate('emailAccount.mismatch');
      return;
    }
    this.busy = true;
    this.message = '';
    const payload: EmailRequestDTO | VerificationRequestDTO | PasswordResetRequestDTO = requesting ? { email: this
      .form
      .controls
      .email
      .value
      .trim() }
      : {
        token: this.token,
        ...(this.mode === 'reset' ? { password: this
          .form
          .controls
          .password
          .value } : {})
      };
    this
      .http
      .post<void>(
      `${this.url}/${this.mode}`,
      payload
    )
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
      next: () => {
        this.busy = false;
        this.done = true;
        this.token = '';
        this
          .form
          .reset();
        this.message = translate(requesting ? 'emailAccount.requested' : 'emailAccount.completed');
      },
      error: () => {
        this.busy = false;
        this.message = translate(requesting ? 'emailAccount.error' : 'emailAccount.invalid');
      },
    });
  }
}
