import { NgTemplateOutlet } from '@angular/common';
import { Component, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  ActivatedRoute,
  Router,
  RouterLink,
  RouterLinkActive,
} from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import { fromEvent } from 'rxjs';
import { OptimizedImageDirective } from '../../directives/optimized-image.directive';
import { AuthService } from '../../services/auth.service';
import { NotificationAudience } from '../../models/dto/response/notification-response-dto';
import { SessionService } from '../../services/session.service';
import { basePath } from '../../utils/base-path';
import { HeaderMenuComponent, MenuLink } from '../header/components/header-menu/header-menu.component';
import { NotificationBellComponent } from '../notification-bell/notification-bell.component';

export interface AdminSection {
  // Clave de traducción del enlace.
  labelKey: string;
  path: string;
}

// Secciones administrativas. El operador tiene su tablero como inicio y conserva solo clientes y reservas.
export const ADMIN_SECTIONS: AdminSection[] = [
  { labelKey: 'adminHeader.sections.clients', path: 'clients' },
  { labelKey: 'adminHeader.sections.reservations', path: 'reservations' },
  { labelKey: 'adminHeader.sections.accounting', path: 'accounting' },
  { labelKey: 'adminHeader.sections.controlTime', path: 'control-time' },
  { labelKey: 'adminHeader.sections.roomTypes', path: 'room-types' },
  { labelKey: 'adminHeader.sections.rooms', path: 'rooms' },
  { labelKey: 'adminHeader.sections.services', path: 'services' },
  { labelKey: 'adminHeader.sections.administrators', path: 'administrators' },
  { labelKey: 'adminHeader.sections.operators', path: 'operators' },
  { labelKey: 'adminHeader.sections.workers', path: 'workers' },
];

// En pantallas estrechas las secciones se abren desde el botón del menú lateral.
// El trabajador solo tiene el enlace a sus habitaciones.
const SECTIONS_BAR_MIN_WIDTH = { admin: 1200, operator: 1200, worker: 900 };
// Igual que en la barra pública: por debajo, las acciones de la cuenta también pasan al menú lateral.
const COMPACT_WIDTH = 1100;

/**
 * Barra de las páginas de administración. Reemplaza la barra de la landing:
 * los enlaces se arman con la id del administrador que viene en la URL.
 * Tiene el mismo menú lateral que el sitio público, con el selector de idioma.
 */
@Component({
  selector: 'app-admin-header',
  imports: [
    NgTemplateOutlet,
    OptimizedImageDirective,
    RouterLink,
    RouterLinkActive,
    TranslocoPipe,
    HeaderMenuComponent,
    NotificationBellComponent,
  ],
  templateUrl: './admin-header.component.html',
  styleUrl: './admin-header.component.scss',
})
export class AdminHeaderComponent {
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);

  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  readonly isOperator = basePath(this.route) === '/operator';
  // Janitor o laborer: su portal es una sola página y no tiene perfil.
  readonly isWorker = basePath(this.route) === '/worker';
  readonly sections = this.isWorker
    ? []
    : this.isOperator
      ? ADMIN_SECTIONS.filter(
        (section) =>
          section.path === 'clients' || section.path === 'reservations',
      )
      : ADMIN_SECTIONS;
  // Nombre del inicio del área: panel, tablero o habitaciones del trabajador.
  readonly homeLabelKey = this.isWorker
    ? 'adminHeader.myRooms'
    : this.isOperator
      ? 'adminHeader.frontDesk'
      : 'adminHeader.adminPanel';
  get base(): string {
    return basePath(this.route);
  }
  get adminId(): number | undefined {
    return this.session.profile()?.adminId;
  }
  // Inicio del área (panel o tablero) y sus secciones. Los muestran la barra de secciones y el menú lateral.
  get menuLinks(): MenuLink[] {
    return [
      {
        labelKey: this.homeLabelKey,
        path: this.base,
        highlight: true,
        exact: true,
      },
      ...this
        .sections
        .map((section) => ({
        labelKey: section.labelKey,
        path: `${this.base}/${section.path}`,
        highlight: true,
      })),
    ];
  }
  // El administrador conserva todas las secciones en el menú lateral, pero solo el inicio en la barra.
  get sectionBarLinks(): MenuLink[] {
    if (this.isOperator || this.isWorker) {
      return this.menuLinks;
    }
    return this.menuLinks.slice(0, 1);
  }
  private readonly sectionsBarMinWidth = this.isWorker
    ? SECTIONS_BAR_MIN_WIDTH.worker
    : this.isOperator
      ? SECTIONS_BAR_MIN_WIDTH.operator
      : SECTIONS_BAR_MIN_WIDTH.admin;
  showSectionsBar = window.innerWidth >= this.sectionsBarMinWidth;
  compactHeader = window.innerWidth < COMPACT_WIDTH;

  constructor() {
    fromEvent(window, 'resize')
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.updateHeaderLayout());
  }

  /**
   * Área de la campana según la página: administración, recepción o el oficio del trabajador.
   * Sin el rol correspondiente no se muestra; el servidor también rechaza un área ajena.
   */
  get notificationAudience(): NotificationAudience | undefined {
    const roles = this
      .session
      .profile()
      ?.roles ?? [];
    if (this.isWorker) {
      return roles.includes('JANITOR') ? 'JANITOR' : roles.includes('LABORER') ? 'LABORER' : undefined;
    }
    if (this.isOperator) {
      return roles.includes('OPERATOR') ? 'OPERATOR' : undefined;
    }
    return roles.includes('ADMIN') ? 'ADMIN' : undefined;
  }

  async logout(): Promise<void> {
    if (!await this.auth.logout()) {
      alert(translate('auth.errors.signOutFailed')); 
      return;
    }
    void this
      .router
      .navigate(['/']);
  }
  updateHeaderLayout(): void {
    this.showSectionsBar = window.innerWidth >= this.sectionsBarMinWidth;
    this.compactHeader = window.innerWidth < COMPACT_WIDTH;
  }
}
