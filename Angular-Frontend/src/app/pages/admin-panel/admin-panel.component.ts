import { SessionService } from '../../services/session.service';
import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { EMPTY, catchError, forkJoin, of, switchMap } from 'rxjs';
import { AdminHeaderComponent } from '../../components/admin-header/admin-header.component';
import { ButtonComponent } from '../../components/button/button.component';
import { SkeletonComponent } from '../../components/skeleton/skeleton.component';
import { PanelCountsDTO } from '../../models/dto/response/panel-counts-response-dto';
import { AdministratorService } from '../../services/administrator.service';
import { PanelService } from '../../services/panel.service';
import { basePath } from '../../utils/base-path';
import { errorPageCode, showErrorPage } from '../../utils/error-page';

// Las propiedades terminadas en Key guardan claves de traducción.
interface PanelCard {
  // Contabilidad y reloj no tienen un total de registros en PanelCountsDTO.
  key?: keyof PanelCountsDTO;
  titleKey: string;
  descriptionKey: string;
  path: string;
}

/** Carga los totales del panel. Los servicios HTTP se encargan de consultar el backend. */
@Component({
  selector: 'app-admin-panel',
  imports: [SkeletonComponent, RouterLink, ButtonComponent, AdminHeaderComponent, TranslocoPipe],
  templateUrl: './admin-panel.component.html',
  styleUrl: './admin-panel.component.scss',
})
export class AdminPanelComponent implements OnInit {
  private readonly session = inject(SessionService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly administrators = inject(AdministratorService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  administratorName = '';
  private readonly panelService = inject(PanelService);
  private readonly translations = inject(TranslocoService);
  resettingDatabase = false;
  resetDatabaseError = false;

  // El borrado es irreversible y solo se envía después de confirmar sus consecuencias.
  resetDatabase(): void {
    if (this.resettingDatabase || !confirm(this.translations.translate('adminPanel.resetConfirm'))) {
      return;
    }
    this.resettingDatabase = true;
    this.resetDatabaseError = false;
    this.panelService.resetDatabase().pipe(
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({
      next: () => {
        this.session.clear();
        alert(this.translations.translate('adminPanel.resetSuccess'));
        void this.router.navigate(['/login']);
      },
      error: () => {
        this.resettingDatabase = false;
        this.resetDatabaseError = true;
      },
    });
  }
  // /admin: las tarjetas enlazan a las secciones de este administrador.
  get base(): string {
    return basePath(this.route);
  }

  readonly cards: PanelCard[] = [
    {
      key: 'clients',
      titleKey: 'adminHeader.sections.clients',
      descriptionKey: 'adminPanel.cards.clients',
      path: 'clients',
    },
    {
      key: 'reservations',
      titleKey: 'adminHeader.sections.reservations',
      descriptionKey: 'adminPanel.cards.reservations',
      path: 'reservations',
    },
    {
      titleKey: 'adminHeader.sections.accounting',
      descriptionKey: 'adminPanel.cards.accounting',
      path: 'accounting',
    },
    {
      titleKey: 'adminHeader.sections.controlTime',
      descriptionKey: 'adminPanel.cards.controlTime',
      path: 'control-time',
    },
    {
      key: 'roomTypes',
      titleKey: 'adminHeader.sections.roomTypes',
      descriptionKey: 'adminPanel.cards.roomTypes',
      path: 'room-types',
    },
    {
      key: 'rooms',
      titleKey: 'adminHeader.sections.rooms',
      descriptionKey: 'adminPanel.cards.rooms',
      path: 'rooms',
    },
    {
      key: 'services',
      titleKey: 'adminHeader.sections.services',
      descriptionKey: 'adminPanel.cards.services',
      path: 'services',
    },
    {
      key: 'administrators',
      titleKey: 'adminHeader.sections.administrators',
      descriptionKey: 'adminPanel.cards.administrators',
      path: 'administrators',
    },
    {
      key: 'operators',
      titleKey: 'adminHeader.sections.operators',
      descriptionKey: 'adminPanel.cards.operators',
      path: 'operators',
    },
    {
      key: 'workers',
      titleKey: 'adminHeader.sections.workers',
      descriptionKey: 'adminPanel.cards.workers',
      path: 'workers',
    },
  ];

  counts: PanelCountsDTO | undefined;
  loading = true;
  loadError = false;

  ngOnInit(): void {
    this
      .route
      .paramMap
      .pipe(
      // Si cambia el administrador de la ruta, switchMap descarta su lectura pendiente antes de mostrar el nuevo panel.
      switchMap((params) => {
        const id = Number(this.session.profile()?.adminId);
        this.loading = true;
        this.loadError = false;
        this.counts = undefined;
        this.administratorName = '';
        if (!Number.isSafeInteger(id) || id <= 0) {
          showErrorPage(this.router, this.route, 400);
          return EMPTY;
        }
        // El administrador es obligatorio. Si fallan los totales, los enlaces del panel siguen disponibles.
        return forkJoin({
          administrator: this
            .administrators
            .getById(id),
          counts: this
            .panelService
            .getCounts()
            .pipe(
            catchError(() => {
              this.loadError = true;
              return of(undefined);
            }),
          ),
        }).pipe(catchError((error: unknown) => {
          showErrorPage(this.router, this.route, errorPageCode(error));
          return EMPTY;
        }));
      }),
      takeUntilDestroyed(this.destroyRef),
    )
      .subscribe(({ administrator, counts }) => {
      this.administratorName = administrator.name;
      this.counts = counts;
      this.loading = false;
    });
  }
}
