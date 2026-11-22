import { AsyncPipe, NgTemplateOutlet } from '@angular/common';
import { Component, Input, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import { catchError, fromEvent, of, switchMap } from 'rxjs';
import { OptimizedImageDirective } from '../../directives/optimized-image.directive';
import { AuthService } from '../../services/auth.service';
import { ClientService } from '../../services/client.service';
import { SessionProfile, SessionService } from '../../services/session.service';
import { NotificationBellComponent } from '../notification-bell/notification-bell.component';
import { HeaderMenuComponent, MenuLink } from './components/header-menu/header-menu.component';

// Enlaces del menú lateral del sitio público. Van a /hotel: la portada también abre con sesión,
// mientras que / sigue llevando a cada rol a su área.
const MENU_LINKS: MenuLink[] = [
  { labelKey: 'header.nav.home', path: '/hotel' },
  { labelKey: 'header.nav.hotel', path: '/hotel', fragment: 'video-section' },
  { labelKey: 'header.nav.suites', path: '/hotel', fragment: 'rooms-section' },
  { labelKey: 'header.nav.services', path: '/hotel', fragment: 'services-section' },
  { labelKey: 'header.nav.catalog', path: '/services-catalog', highlight: true },
];

@Component({
  selector: 'app-header',
  imports: [
    OptimizedImageDirective,
    RouterLink,
    AsyncPipe,
    NgTemplateOutlet,
    HeaderMenuComponent,
    NotificationBellComponent,
    TranslocoPipe,
  ],
  templateUrl: './header.component.html',
  styleUrl: './header.component.scss',
})
export class HeaderComponent {
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  readonly profile$ = this.session.profile$;
  get currentClientId(): number | undefined {
    return this.session.clientId();
  }

  get isStaff(): boolean {
    const roles = this.session.profile()?.roles ?? [];
    return roles.some((role) => ['ADMIN', 'OPERATOR', 'JANITOR', 'LABORER'].includes(role));
  }

  // La campana de esta barra muestra los avisos del área del cliente. El personal la tiene en su propia barra.
  get hasClientArea(): boolean {
    return this.session.clientId() !== undefined;
  }

  private readonly clients = inject(ClientService);
  readonly client$ = this
    .session
    .profile$
    .pipe(
    // Al cambiar la sesión, switchMap descarta la lectura anterior del perfil del cliente.
    switchMap(() => {
      const id = this.session.clientId();
      return id === undefined
        ? of(undefined)
        : this
          .clients
          .getById(id)
          .pipe(catchError(() => of(undefined)));
    }),
  );
  private readonly router = inject(Router);
  readonly menuLinks = MENU_LINKS;

  // La landing lo oculta mientras el video del hotel ocupa toda la pantalla.
  @Input() isHidden = false;
  @Input() solid = false;
  @Input() animateIntro = false;
  compactHeader = window.innerWidth < 1100;
  isScrolled = false;

  constructor() {
    // fromEvent convierte eventos del navegador en flujos. takeUntilDestroyed retira sus listeners al destruir el encabezado.
    fromEvent(window, 'scroll')
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.updateScroll());
    fromEvent(window, 'resize')
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.updateHeaderLayout());
  }

  get isSolidHeader(): boolean {
    return this.solid || this.isScrolled;
  }

  // El destino refleja el rol activo. La autorización de cada pantalla sigue a cargo del servidor.
  accountPath(profile: SessionProfile): string {
    if (profile.roles.includes('ADMIN') && profile.adminId !== undefined) return '/admin';
    if (profile.roles.includes('OPERATOR') && profile.operatorId !== undefined) return '/operator';
    if ((profile.roles.includes('JANITOR') || profile.roles.includes('LABORER')) && profile.workerId !== undefined) return '/worker';
    return '/profile';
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
  // Dos umbrales evitan alternar el estado continuamente cerca del punto de cambio.
  updateScroll(): void {
    this.isScrolled = window.scrollY > (this.isScrolled ? 24 : 80);
  }
  updateHeaderLayout(): void {
    this.compactHeader = window.innerWidth < 1100;
  }
}
