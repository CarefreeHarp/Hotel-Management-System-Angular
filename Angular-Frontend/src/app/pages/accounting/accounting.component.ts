import { ApplicationTimeService } from '../../services/application-time.service';
import {
  AsyncPipe,
  CurrencyPipe,
  DatePipe,
  DecimalPipe,
} from '@angular/common';
import { Component, DestroyRef, ViewChild, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import {
  catchError,
  combineLatest,
  forkJoin,
  from,
  map,
  Observable,
  of,
  startWith,
  Subject,
  switchMap,
  timer,
} from 'rxjs';
import { AdminHeaderComponent } from '../../components/admin-header/admin-header.component';
import { ButtonComponent } from '../../components/button/button.component';
import { SkeletonComponent } from '../../components/skeleton/skeleton.component';
import { AccountingDashboardDTO } from '../../models/dto/response/accounting-response-dto';
import { AccountingService } from '../../services/accounting.service';
import { basePath } from '../../utils/base-path';
import {
  AccountingCharts,
  buildAccountingCharts,
  statusLabel,
} from './accounting-chart-options';
import { AccountingOverviewComponent } from './components/accounting-overview/accounting-overview.component';
import { AnalyticsChartComponent } from './components/analytics-chart/analytics-chart.component';

interface AccountingState {
  loading: boolean;
  data?: AccountingDashboardDTO;
  charts?: AccountingCharts;
  reservationCount?: number;
  error: string;
}

/** La URL conserva el período. Cada cambio reemplaza la lectura anterior y AsyncPipe libera la suscripción. */
@Component({
  selector: 'app-accounting',
  imports: [
    AsyncPipe,
    CurrencyPipe,
    DatePipe,
    DecimalPipe,
    FormsModule,
    AdminHeaderComponent,
    ButtonComponent,
    SkeletonComponent,
    AccountingOverviewComponent,
    AnalyticsChartComponent,
    TranslocoPipe,
  ],
  templateUrl: './accounting.component.html',
  styleUrl: './accounting.component.scss',
})
export class AccountingComponent {
  private readonly service = inject(AccountingService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly refreshSubject = new Subject<void>();
  private readonly year = ApplicationTimeService
    .now()
    .getFullYear();
  from = `${this.year}-01-01`;
  to = `${this.year + 1}-12-31`;
  readonly statusLabel = statusLabel;
  downloading = false;
  downloadComplete = false;
  private downloadResetTimer?: ReturnType<typeof setTimeout>;
  downloadError = '';
  @ViewChild('trendChart') private trendChart?: AnalyticsChartComponent;
  @ViewChild('statusChart') private statusChart?: AnalyticsChartComponent;
  @ViewChild('roomChart') private roomChart?: AnalyticsChartComponent;
  @ViewChild('serviceChart') private serviceChart?: AnalyticsChartComponent;

  constructor() {
    this.destroyRef.onDestroy(() => clearTimeout(this.downloadResetTimer));
  }
  // combineLatest conserva los filtros actuales al reintentar. startWith permite la primera lectura sin pulsar un botón.
  readonly state$: Observable<AccountingState> = combineLatest([
    this
      .route
      .queryParamMap,
    this
      .refreshSubject
      .pipe(startWith(undefined)),
  ]).pipe(
    // Los filtros cambian únicamente consultas de lectura, por lo que se cancela la anterior.
    switchMap(([params]) => {
      this.from = params.get('from') ?? `${this.year}-01-01`;
      this.to = params.get('to') ?? `${this.year + 1}-12-31`;
      return this
        .service
        .getDashboard({ from: this.from, to: this.to })
        .pipe(
        map((data) => ({
          loading: false,
          data,
          charts: buildAccountingCharts(data),
          reservationCount: data
            .trend
            .reduce(
            (total, item) => total + item.reservations,
            0,
          ),
          error: '',
        })),
        // El error queda dentro de la consulta. Cambiar filtros o reintentar mantiene vivo el flujo.
        catchError(() =>
          of({
            loading: false,
            error: translate('accounting.loadError'),
          }),
        ),
        startWith({ loading: true, error: '' }),
      );
    }),
  );

  applyFilters(): void {
    if (!this.from || !this.to || this.from > this.to) {
      return;
    }
    void this
      .router
      .navigate([basePath(this.route), 'accounting'], {
      queryParams: { from: this.from, to: this.to },
    });
  }

  retry(): void {
    this
      .refreshSubject
      .next();
  }

  downloadPdf(data: AccountingDashboardDTO): void {
    if (this.downloading) {
      return;
    }
    this.downloading = true;
    this.downloadComplete = false;
    clearTimeout(this.downloadResetTimer);
    this.downloadError = '';
    if (!this.trendChart || !this.statusChart || (data.roomTypes.length > 0 && !this.roomChart) || (data.services.length > 0 && !this.serviceChart)) {
      this.downloading = false;
      this.downloadError = translate('accounting.pdfError');
      return;
    }
    // Se captura el estado visible antes de iniciar la solicitud y se conserva el mismo resumen.
    const images = Promise.all([
      this.captureChart(this.trendChart, 'accounting.trend.empty'),
      this.captureChart(this.statusChart, 'accounting.status.empty'),
      this.captureChart(this.roomChart, 'accounting.roomTypes.empty'),
      this.captureChart(this.serviceChart, 'accounting.services.empty'),
    ]);
    // El temporizador permite ver la animación sin anunciar éxito antes de recibir el archivo.
    forkJoin({
      pdf: from(images).pipe(switchMap((charts) => this.service.downloadPdf(data, charts))),
      animation: timer(1200),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ pdf }) => {
          const url = URL.createObjectURL(pdf);
          const link = document.createElement('a');
          link.href = url;
          link.download = `contabilidad-${data.from}-${data.to}.pdf`;
          link.click();
          URL.revokeObjectURL(url);
          this.downloading = false;
          this.downloadComplete = true;
          this.downloadResetTimer = setTimeout(() => {
            this.downloadComplete = false;
          }, 1800);
        },
        error: () => {
          this.downloading = false;
          this.downloadError = translate('accounting.pdfError');
        },
      });
  }

  private captureChart(
    chart: AnalyticsChartComponent | undefined,
    emptyMessage: string
  ): Promise<string> {
    if (chart) {
      return chart.capture();
    }
    // Si no hay gráfica, el PDF muestra el mismo aviso de ausencia de datos del tablero.
    const canvas = document.createElement('canvas');
    canvas.width = 1000;
    canvas.height = 180;
    const context = canvas.getContext('2d');
    if (!context) {
      return Promise.reject(new Error('Chart image is unavailable'));
    }
    context.fillStyle = '#ffffff';
    context.fillRect(0, 0, canvas.width, canvas.height);
    context.fillStyle = '#263d43';
    context.font = '24px sans-serif';
    context.textAlign = 'center';
    context.fillText(translate(emptyMessage), canvas.width / 2, canvas.height / 2);
    return Promise.resolve(canvas.toDataURL('image/png'));
  }
}
