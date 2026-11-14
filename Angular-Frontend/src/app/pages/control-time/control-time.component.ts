import { SessionService } from '../../services/session.service';
import { AsyncPipe, DatePipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import { catchError, EMPTY, exhaustMap, finalize, Subject } from 'rxjs';
import { AdminHeaderComponent } from '../../components/admin-header/admin-header.component';
import { ButtonComponent } from '../../components/button/button.component';
import { ApplicationTimeService } from '../../services/application-time.service';

/** Inicia el avance y observa su progreso. No bloquea las otras operaciones de la aplicación. */
@Component({
  selector: 'app-control-time',
  imports: [AdminHeaderComponent, ButtonComponent, FormsModule, AsyncPipe, DatePipe, TranslocoPipe],
  templateUrl: './control-time.component.html',
  styleUrl: './control-time.component.scss',
})
export class ControlTimeComponent {
  private readonly session = inject(SessionService);
  private readonly clock = inject(ApplicationTimeService);
  private readonly route = inject(ActivatedRoute);
  private readonly advanceSubject = new Subject<void>();
  readonly state$ = this
    .clock
    .state$;
  destination = '';
  busy = false;
  error = '';

  constructor() {
    this
      .advanceSubject
      .pipe(
      // exhaustMap ignora otro envío mientras responde la petición inicial. El avance continúa después en el backend.
      exhaustMap(() => {
        const adminId = Number(this.session.profile()?.adminId);
        if (!Number.isSafeInteger(adminId) || adminId < 1 || !this.destination) {
          return EMPTY;
        }
        this.busy = true;
        this.error = '';
        return this
          .clock
          .advance(adminId, this.destination)
          .pipe(
          catchError(() => {
            this.error = translate('controlTime.error');
            return EMPTY;
          }),
          // busy cubre esta petición HTTP. state.advancing refleja por separado si el reloj sigue recorriendo el intervalo.
          finalize(() => { this.busy = false; }),
        );
      }),
      takeUntilDestroyed(),
    )
      .subscribe();
  }

  advance(): void {
    this
      .advanceSubject
      .next();
  }
}
