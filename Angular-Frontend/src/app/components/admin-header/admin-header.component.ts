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

// Secciones administrativas. El operador tiene su tablero como inicio y conserva clientes, reservas y mensajes.
export const ADMIN_SECTIONS: AdminSection[] = [
  {
    labelKey: 'adminHeader.sections.controlTime',
    path: 'control-time',
  },
  {
    labelKey: 'adminHeader.sections.accounting',
    path: 'accounting',
  },
  { labelKey: 'adminHeader.sections.clients', path: 'clients' },
  { labelKey: 'adminHeader.sections.reservations', path: 'reservations' },
  { labelKey: 'adminHeader.sections.roomTypes', path: 'room-types' },
  { labelKey: 'adminHeader.sections.rooms', path: 'rooms' },
  { labelKey: 'adminHeader.sections.services', path: 'services' },
  { labelKey: 'adminHeader.sections.administrators', path: 'administrators' },
  { labelKey: 'adminHeader.sections.operators', path: 'operators' },
  // Chat con los operarios a cargo; en recepción, con el administrador.
  { labelKey: 'adminHeader.sections.messages', path: 'messages' },
  { labelKey: 'adminHeader.sections.workers', path: 'workers' },
];

const DESKTOP_SIDEBAR_QUERY = '(min-width: 64rem)';
const WORKER_NAV_MIN_WIDTH = 900;
const WORKER_ACTIONS_MIN_WIDTH = 1100;

/**
 * Encabezado del personal. Admin y recepción usan el menú como barra lateral de escritorio
 * o como diálogo en pantallas estrechas. El portal de trabajadores conserva su encabezado.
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
  host: {
    '[class.staff-sidebar-layout]': '!isWorker',
    '[class.is-sidebar-expanded]': 'docked && sidebarExpanded',
    '[class.animate-sidebar]': 'animateSidebar',
  },
})
export class AdminHeaderComponent {
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);

  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  readonly base = basePath(this.route);
  readonly isOperator = this.base === '/operator';
  // Janitor o laborer: su portal es una sola página y no tiene perfil.
  readonly isWorker = this.base === '/worker';
  private readonly desktopViewport = window.matchMedia(DESKTOP_SIDEBAR_QUERY);
  private readonly sidebarStorageKey = `atlan-staff-sidebar${this.base}`;
  docked = !this.isWorker && this.desktopViewport.matches;
  animateSidebar = false;
  // Las páginas del área crean su propio encabezado. La preferencia se conserva al navegar en la pestaña.
  sidebarExpanded = !this.isWorker && sessionStorage.getItem(this.sidebarStorageKey) !== 'collapsed';
  showWorkerNavigation = this.isWorker && window.innerWidth >= WORKER_NAV_MIN_WIDTH;
  showWorkerActions = this.isWorker && window.innerWidth >= WORKER_ACTIONS_MIN_WIDTH;
  readonly sections = this.isWorker
    ? []
    : this.isOperator
      ? ADMIN_SECTIONS.filter(
        (section) =>
          section.path === 'clients' || section.path === 'reservations' || section.path === 'messages',
      )
      : ADMIN_SECTIONS;
  // Nombre del inicio del área: panel, tablero o habitaciones del trabajador.
  readonly homeLabelKey = this.isWorker
    ? 'adminHeader.myRooms'
    : this.isOperator
      ? 'adminHeader.frontDesk'
      : 'adminHeader.adminPanel';
  get adminId(): number | undefined {
    return this.session.profile()?.adminId;
  }
  // Recepción y administración tienen destinos distintos, con el inicio activo solo en su ruta exacta.
  get menuLinks(): MenuLink[] {
    return [
      {
        labelKey: this.homeLabelKey,
        path: this.base,
        highlight: true,
        exact: true,
        ...(!this.isWorker ? { id: 'staff-home' } : {}),
      },
      ...this.sections.map((section) => ({
        labelKey: section.labelKey,
        path: `${this.base}/${section.path}`,
        highlight: true,
        ...(section.path === 'reservations' ? { id: 'staff-reservations' } : {}),
      })),
    ];
  }

  constructor() {
    if (this.isWorker) {
      fromEvent(
        window,
        'resize',
      )
        .pipe(takeUntilDestroyed())
        .subscribe(() => {
          this.showWorkerNavigation = window.innerWidth >= WORKER_NAV_MIN_WIDTH;
          this.showWorkerActions = window.innerWidth >= WORKER_ACTIONS_MIN_WIDTH;
        });
      return;
    }

    // matchMedia solo emite al cruzar el ancho de escritorio. En móvil el diálogo comienza cerrado.
    fromEvent<MediaQueryListEvent>(
      this.desktopViewport,
      'change',
    )
      .pipe(takeUntilDestroyed())
      .subscribe(({ matches }) => {
        this.animateSidebar = false;
        this.docked = matches;
      });
  }

  toggleMenu(menu: HeaderMenuComponent): void {
    if (!this.docked) {
      menu.open();
      return;
    }

    // La página reserva el ancho de inmediato al entrar. El desplazamiento se anima al pulsar el botón.
    this.animateSidebar = true;
    this.sidebarExpanded = !this.sidebarExpanded;
    if (this.sidebarExpanded) {
      sessionStorage.removeItem(this.sidebarStorageKey);
    } else {
      sessionStorage.setItem(
        this.sidebarStorageKey,
        'collapsed',
      );
    }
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
}
