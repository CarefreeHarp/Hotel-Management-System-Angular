import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import { catchError, EMPTY, exhaustMap, Observable, Subject, switchMap, tap } from 'rxjs';
import { AdminHeaderComponent } from '../../components/admin-header/admin-header.component';
import { ButtonComponent } from '../../components/button/button.component';
import { ListControlsComponent } from '../../components/list-controls/list-controls.component';
import {
  RecordCard,
  RecordCardsComponent,
} from '../../components/record-cards/record-cards.component';
import { SkeletonComponent } from '../../components/skeleton/skeleton.component';
import { WorkerDTO } from '../../models/dto/response/worker-dto';
import { WorkerType } from '../../models/enums/worker-type';
import { WorkerService } from '../../services/worker.service';
import { apiErrorMessage } from '../../utils/api-error';
import { basePath } from '../../utils/base-path';
import { errorPageCode, showErrorPage } from '../../utils/error-page';
import {
  compareRecords,
  initialListState,
  ListFilter,
  matchesSearch,
} from '../../utils/list-state';
import { WorkerTableComponent } from './components/worker-table/worker-table.component';

/** Coordina la lista de trabajadores, su filtro por tipo y el borrado. Los componentes hijos presentan los registros. */
@Component({
  selector: 'app-workers-list',
  imports: [
    SkeletonComponent,
    ListControlsComponent,
    RecordCardsComponent,
    AdminHeaderComponent,
    RouterLink,
    ButtonComponent,
    WorkerTableComponent,
    TranslocoPipe,
  ],
  templateUrl: './workers-list.component.html',
  styleUrl: './workers-list.component.scss',
})
export class WorkersListComponent implements OnInit {

  private readonly actionSubject = new Subject<WorkerDTO>();
  private readonly loadSubject = new Subject<void>();
  private readonly workerService = inject(WorkerService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  listState = initialListState();
  workers: WorkerDTO[] = [];
  isLoading = true;
  message = '';
  errorMessage = '';

  get base(): string {
    return basePath(this.route);
  }

  get filters(): ListFilter[] {
    return [
      {
        key: 'type',
        labelKey: 'workers.fields.type',
        options: Object
          .values(WorkerType)
          .map((type) => ({
          value: type,
          label: translate('enums.workerType.' + type),
        })),
      },
    ];
  }

  get filteredItems(): WorkerDTO[] {
    return this
      .workers
      .filter(
        (item) =>
          matchesSearch(this
            .listState
            .search, [
            item.workerId,
            item.name,
            item.lastName,
            item.email,
          ]) &&
          (!this
            .listState
            .filters['type'] || item.type === this
            .listState
            .filters['type']),
      )
      .sort((a, b) =>
        compareRecords(
          this
            .listState
            .sort,
          a.workerId,
          b.workerId,
          a.name + ' ' + a.lastName,
          b.name + ' ' + b.lastName,
        ),
      );
  }

  get cards(): RecordCard[] {
    return this
      .filteredItems
      .map((item) => ({
      id: item.workerId,
      title: item.name + ' ' + item.lastName,
      details: [
        { labelKey: 'common.fields.email', value: item.email },
        { labelKey: 'workers.fields.type', value: translate('enums.workerType.' + item.type) },
      ],
      detailUrl: `${this.base}/workers/${item.workerId}`,
      editUrl: `${this.base}/workers/${item.workerId}/edit`,
      canDelete: true,
    }));
  }

  constructor() {
    // exhaustMap evita ejecutar otra acción mientras termina la petición actual.
    this
      .actionSubject
      .pipe(
      exhaustMap((item) => this.performAction(item)),
      takeUntilDestroyed(),
    )
      .subscribe();
    // Una recarga sustituye la lectura anterior. Las escrituras usan un flujo independiente.
    this
      .loadSubject
      .pipe(
      switchMap(() => this.loadRecords()),
      takeUntilDestroyed(),
    )
      .subscribe();
  }

  ngOnInit(): void {
    if (this
      .route
      .snapshot
      .queryParamMap
      .get('created') === 'true') {
      this.message = translate('workers.list.created');
    }
    this.loadWorkers();
  }

  loadWorkers(): void {
    this
      .loadSubject
      .next();
  }

  deleteWorker(item: WorkerDTO): void {
    this
      .actionSubject
      .next(item);
  }

  deleteCard(id: number): void {
    const item = this
      .workers
      .find((worker) => worker.workerId === id);
    if (item) {
      this.deleteWorker(item);
    }
  }

  private loadRecords(): Observable<unknown> {
    return this
      .workerService
      .getAll()
      .pipe(
      tap((workers) => {
        this.workers = workers;
        this.isLoading = false;
      }),
      catchError((error: unknown) => {
        showErrorPage(this.router, this.route, errorPageCode(error));
        return EMPTY;
      }),
    );
  }

  private performAction(item: WorkerDTO): Observable<unknown> {
    this.message = '';
    this.errorMessage = '';
    const fullName = `${item.name} ${item.lastName}`;
    if (!confirm(translate('workers.list.confirmDelete', { name: fullName }))) {
      return EMPTY;
    }
    return this
      .workerService
      .delete(item.workerId)
      .pipe(
      tap(() => {
        this.message = translate('workers.list.deleted', { name: fullName });
        this.loadWorkers();
      }),
      catchError((error: HttpErrorResponse) => {
        this.errorMessage = apiErrorMessage(error, 'workers.list.deleteError', { name: fullName });
        return EMPTY;
      }),
    );
  }
}
