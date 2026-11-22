import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { catchError, EMPTY, exhaustMap, finalize, forkJoin, Observable, Subject, switchMap, tap } from 'rxjs';
import { AdminHeaderComponent } from '../../components/admin-header/admin-header.component';
import { ButtonComponent } from '../../components/button/button.component';
import { PageHeadingComponent } from '../../components/page-heading/page-heading.component';
import { SkeletonComponent } from '../../components/skeleton/skeleton.component';
import { RoomDetailDTO } from '../../models/dto/response/room-detail-dto';
import { RoomTypeOptionDTO } from '../../models/dto/response/room-type-option-dto';
import { ActivationStatus } from '../../models/enums/activation-status';
import { RoomStatus } from '../../models/enums/room-status';
import { RoomTypeService } from '../../services/room-type.service';
import { RoomService } from '../../services/room.service';
import { RoomRequestDTO } from '../../models/dto/request/room-request-dto';
import { clearApiErrors, showApiErrors } from '../../utils/api-error';
import { basePath } from '../../utils/base-path';
import { catchErrorPage, showErrorPage } from '../../utils/error-page';
import { wholeNumber } from '../../utils/form-validators';
import { RoomFieldsComponent } from './components/room-fields/room-fields.component';

/** Coordina la carga y el guardado de habitaciones. Los campos reutilizables reciben el formulario. */
@Component({
  selector: 'app-rooms-form',
  imports: [
    SkeletonComponent,
    ReactiveFormsModule,
    RouterLink,
    AdminHeaderComponent,
    PageHeadingComponent,
    ButtonComponent,
    RoomFieldsComponent,
    TranslocoPipe,
  ],
  templateUrl: './rooms-form.component.html',
  styleUrl: './rooms-form.component.scss',
})
export class RoomsFormComponent {
  private readonly saveSubject = new Subject<void>();
  private readonly service = inject(RoomService);
  private readonly roomTypeService = inject(RoomTypeService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  get base(): string {
    return basePath(this.route);
  }
  item: RoomDetailDTO | undefined;
  roomTypes: RoomTypeOptionDTO[] = [];
  submitted = false;
  loading = true;
  saving = false;
  error = '';
  // El número, el piso y el tipo se muestran solo como referencia del inventario fijo.
  readonly form = new FormGroup({
    activationStatus: new FormControl(ActivationStatus.ACTIVE, {
      nonNullable: true,
      validators: [Validators.required],
    }),
    number: new FormControl<number | null>({ value: null, disabled: true }, [
      Validators.required,
      Validators.min(1),
      Validators.max(9999),
      wholeNumber,
    ]),
    floor: new FormControl<number | null>({ value: null, disabled: true }, [
      Validators.required,
      Validators.min(0),
      Validators.max(200),
      wholeNumber,
    ]),
    status: new FormControl(RoomStatus.AVAILABLE, {
      nonNullable: true,
      validators: [
        Validators.required,
        (control) =>
          Object
            .values(RoomStatus)
            .includes(control.value)
            ? null
            : { status: true },
      ],
    }),
    roomTypeId: new FormControl<number | null>({ value: null, disabled: true }, [Validators.required]),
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

    this
      .route
      .paramMap
      .pipe(
        // switchMap descarta la lectura anterior si cambia la ruta para mostrar solo la más reciente.
        switchMap((params) => {
          const idParam = params.get('id');
          const id = Number(idParam);
          this.loading = true;
          this.error = '';
          this.item = undefined;
          this.roomTypes = [];
          this.submitted = false;
          this
            .form
            .reset();
          // Una id inválida muestra la pantalla 400. Si la carga falla, la que corresponda.
          if (!Number.isSafeInteger(id) || id <= 0) {
            showErrorPage(this.router, this.route, 400);
            return EMPTY;
          }
          // El selector solo necesita id y nombre de cada tipo.
          // forkJoin espera que terminen todas estas consultas y entrega sus resultados juntos.
          return forkJoin({
            roomTypes: this
              .roomTypeService
              .getOptions(),
            item: this
              .service
              .getById(id),
          }).pipe(catchErrorPage(this.router, this.route));
        }),
        takeUntilDestroyed(),
      )
      .subscribe(({ roomTypes, item }) => {
        this.loading = false;
        this.roomTypes = roomTypes;
        this.item = item;
        if (item) {
          this
            .form
            .patchValue({
            number: item.number,
            floor: item.floor,
            status: item.status,
            activationStatus: item.activationStatus,
            roomTypeId: item
              .roomType
              .roomTypeId,
          });
        }
      });
  }

  save(): void {
    this
      .saveSubject
      .next();
  }

  private saveChanges(): Observable<unknown> {
    if (this.saving || this.loading || !this
      .roomTypes
      .length) {
      return EMPTY;
    }
    this.submitted = true;
    this.error = '';
    clearApiErrors(this.form);
    this
      .form
      .markAllAsTouched();
    if (this
      .form
      .invalid) {
      return EMPTY;
    }
    const value = this
      .form
      .getRawValue();
    const item = this.item;
    if (!item) {
      return EMPTY;
    }
    const data: RoomRequestDTO = {
      status: value.status,
      activationStatus: value.activationStatus,
    };
    this.saving = true;
    const request = this.service.update(
      item.roomId,
      data,
    );
    return request
      .pipe(
        // finalize restablece el estado de guardado tanto si la petición termina bien como si falla.
        finalize(() => {
          this.saving = false;
        }),
      )
      .pipe(
        tap(() => {
          void this
            .router
            .navigate([this.base, 'rooms', item.roomId], {
            queryParams: { saved: true },
          });
        }),
        catchError((error: HttpErrorResponse) => {
          this.error = showApiErrors(this.form, error, {
            roomType: 'roomTypeId',
          });

          return EMPTY;
        }),
      );
  }
}
