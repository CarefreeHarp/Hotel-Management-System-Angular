import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { EMPTY, Observable, catchError, switchMap, tap } from 'rxjs';
import { AdminHeaderComponent } from '../../components/admin-header/admin-header.component';
import { ButtonComponent } from '../../components/button/button.component';
import { PageHeadingComponent } from '../../components/page-heading/page-heading.component';
import { SkeletonComponent } from '../../components/skeleton/skeleton.component';
import { WorkerDTO } from '../../models/dto/response/worker-dto';
import { WorkerService } from '../../services/worker.service';
import { basePath } from '../../utils/base-path';
import { errorPageCode, showErrorPage } from '../../utils/error-page';
import { WorkerInfoComponent } from './components/worker-info/worker-info.component';

@Component({
  selector: 'app-workers-detail',
  imports: [
    SkeletonComponent,
    RouterLink,
    AdminHeaderComponent,
    PageHeadingComponent,
    ButtonComponent,
    WorkerInfoComponent,
    TranslocoPipe,
  ],
  templateUrl: './workers-detail.component.html',
  styleUrl: './workers-detail.component.scss',
})
export class WorkersDetailComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly workerService = inject(WorkerService);
  get base(): string {
    return basePath(this.route);
  }
  item: WorkerDTO | undefined;
  isLoading = true;
  saved = false;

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

  private loadRecord(params: ParamMap): Observable<unknown> {
    this.isLoading = true;
    this.item = undefined;
    const id = Number(params.get('id'));
    this.saved = this
      .route
      .snapshot
      .queryParamMap
      .get('saved') === 'true';
    // Una id inválida muestra la pantalla 400. Si la carga falla, la que corresponda (404, 500…).
    if (!Number.isSafeInteger(id) || id <= 0) {
      showErrorPage(this.router, this.route, 400);
      return EMPTY;
    }
    return this
      .workerService
      .getById(id)
      .pipe(
      tap((worker) => {
        this.item = worker;
        this.isLoading = false;
      }),
      catchError((error: unknown) => {
        showErrorPage(this.router, this.route, errorPageCode(error));
        return EMPTY;
      }),
    );
  }
}
