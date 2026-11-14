import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { EMPTY, Observable, Subject, catchError, exhaustMap, of, switchMap, tap } from 'rxjs';
import { AdminHeaderComponent } from '../../components/admin-header/admin-header.component';
import { ButtonComponent } from '../../components/button/button.component';
import { PageHeadingComponent } from '../../components/page-heading/page-heading.component';
import { SkeletonComponent } from '../../components/skeleton/skeleton.component';
import { WorkerDTO } from '../../models/dto/response/worker-dto';
import { WorkerType } from '../../models/enums/worker-type';
import { WorkerService } from '../../services/worker.service';
import { clearApiErrors, showApiErrors } from '../../utils/api-error';
import { basePath } from '../../utils/base-path';
import { errorPageCode, showErrorPage } from '../../utils/error-page';
import { emailAddress, requiredText } from '../../utils/form-validators';
import { WorkerFieldsComponent } from './components/worker-fields/worker-fields.component';

/** Coordina la carga y el guardado de trabajadores. Los campos reutilizables reciben el formulario. */
@Component({
  selector: 'app-workers-form',
  imports: [
    SkeletonComponent,
    ReactiveFormsModule,
    RouterLink,
    AdminHeaderComponent,
    PageHeadingComponent,
    ButtonComponent,
    WorkerFieldsComponent,
    TranslocoPipe,
  ],
  templateUrl: './workers-form.component.html',
  styleUrl: './workers-form.component.scss',
})
export class WorkersFormComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  private readonly saveSubject = new Subject<void>();
  private readonly workerService = inject(WorkerService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  get base(): string {
    return basePath(this.route);
  }
  item: WorkerDTO | undefined;
  isCreateMode = true;
  isLoading = true;
  isSaving = false;
  submitted = false;
  saveError = '';
  // Mismos límites que la entidad Worker en el backend.
  readonly form = new FormGroup({
    name: new FormControl('', {
      nonNullable: true,
      validators: [requiredText, Validators.maxLength(60)],
    }),
    lastName: new FormControl('', {
      nonNullable: true,
      validators: [requiredText, Validators.maxLength(60)],
    }),
    email: new FormControl('', {
      nonNullable: true,
      // Que no se repita en todo el staff lo revisa el backend (409).
      validators: [requiredText, Validators.maxLength(100), emailAddress],
    }),
    type: new FormControl<WorkerType | null>(null, Validators.required),
    password: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(8), Validators.maxLength(255)],
    }),
  });

  constructor() {
    // exhaustMap ignora nuevos envíos mientras termina el guardado actual.
    this
      .saveSubject
      .pipe(
      exhaustMap(() => this.saveChanges()),
      takeUntilDestroyed(),
    )
      .subscribe();
  }

  ngOnInit(): void {
    this
      .route
      .paramMap
      .pipe(
      // Cambiar de registro cancela sus lecturas anteriores y conserva solo el resultado vigente.
      switchMap((params) => this.loadRecord(params)),
      takeUntilDestroyed(this.destroyRef),
    )
      .subscribe();
  }

  save(): void {
    this
      .saveSubject
      .next();
  }

  private loadRecord(params: ParamMap): Observable<unknown> {
    this.item = undefined;
    this.isLoading = true;
    this
      .form
      .reset();
    this
      .form
      .controls
      .password
      .enable();
    const idParam = params.get('id');
    const id = Number(idParam);
    this.isCreateMode = idParam === null;
    if (!this.isCreateMode) {
      // Al editar no se pide contraseña: el backend conserva la guardada.
      this
        .form
        .controls
        .password
        .disable();
    }
    if (!this.isCreateMode && (!Number.isSafeInteger(id) || id <= 0)) {
      showErrorPage(this.router, this.route, 400);
      return EMPTY;
    }
    const worker$: Observable<WorkerDTO | undefined> = this.isCreateMode
      ? of(undefined)
      : this
        .workerService
        .getById(id);
    return worker$.pipe(
      tap((worker) => {
        this.item = worker;
        if (worker) {
          this
            .form
            .patchValue({
            name: worker.name,
            lastName: worker.lastName,
            email: worker.email,
            type: worker.type,
          });
        }
        this.isLoading = false;
      }),
      catchError((error: unknown) => {
        showErrorPage(this.router, this.route, errorPageCode(error));
        return EMPTY;
      }),
    );
  }

  private saveChanges(): Observable<unknown> {
    this.submitted = true;
    this.saveError = '';
    clearApiErrors(this.form);
    this
      .form
      .markAllAsTouched();
    const value = this
      .form
      .getRawValue();
    if (this
      .form
      .invalid || this.isSaving || value.type === null) {
      return EMPTY;
    }
    const data = {
      name: value
        .name
        .trim(),
      lastName: value
        .lastName
        .trim(),
      email: value
        .email
        .trim(),
      type: value.type,
    };
    this.isSaving = true;
    if (this.isCreateMode) {
      return this
        .workerService
        .add({ ...data, password: value.password })
        .pipe(
        tap(() => {
          void this
            .router
            .navigate([this.base, 'workers'], { queryParams: { created: true } });
        }),
        catchError((error: HttpErrorResponse) => {
          this.showSaveError(error);
          return EMPTY;
        }),
      );
    }
    if (this.item) {
      const id = this
        .item
        .workerId;
      return this
        .workerService
        .update(id, data)
        .pipe(
        tap(() => {
          void this
            .router
            .navigate([this.base, 'workers', id], { queryParams: { saved: true } });
        }),
        catchError((error: HttpErrorResponse) => {
          this.showSaveError(error);
          return EMPTY;
        }),
      );
    }
    this.isSaving = false;
    return EMPTY;
  }

  // Los errores de campo del backend (como un correo ya usado, 409) se muestran bajo su campo.
  private showSaveError(error: HttpErrorResponse): void {
    this.saveError = showApiErrors(this.form, error);
    this.isSaving = false;
  }
}
