import { inject } from '@angular/core';
import { Router, Routes } from '@angular/router';
import { adminGuard, clientGuard, homeRedirectGuard, operatorGuard, workerGuard } from './guards/auth.guard';
import { AdministratorsDetailComponent } from './pages/administrators-detail/administrators-detail.component';
import { AdministratorsFormComponent } from './pages/administrators-form/administrators-form.component';
import { AdministratorsListComponent } from './pages/administrators-list/administrators-list.component';
import { LandingPageComponent } from './pages/landing-page/landing-page.component';
import { OperatorsDetailComponent } from './pages/operators-detail/operators-detail.component';
import { OperatorsFormComponent } from './pages/operators-form/operators-form.component';
import { OperatorsListComponent } from './pages/operators-list/operators-list.component';
import { RoomTypeDetailComponent } from './pages/room-type-detail/room-type-detail.component';
import { RoomTypeFormPageComponent } from './pages/room-type-form-page/room-type-form-page.component';
import { RoomTypeTablePageComponent } from './pages/room-type-table-page/room-type-table-page.component';
import { ServicesDetailComponent } from './pages/services-detail/services-detail.component';
import { ServicesFormComponent } from './pages/services-form/services-form.component';
import { ServicesListComponent } from './pages/services-list/services-list.component';

import { ClientsDetailComponent } from './pages/clients-detail/clients-detail.component';
import { ClientsFormComponent } from './pages/clients-form/clients-form.component';
import { ClientsListComponent } from './pages/clients-list/clients-list.component';

import { RoomsDetailComponent } from './pages/rooms-detail/rooms-detail.component';
import { RoomsFormComponent } from './pages/rooms-form/rooms-form.component';
import { RoomsListComponent } from './pages/rooms-list/rooms-list.component';

import { ClientPaymentHistoryComponent } from './pages/client-payment-history/client-payment-history.component';
import { ClientServicesDetailComponent } from './pages/client-services-detail/client-services-detail.component';
import { ClientServicesListComponent } from './pages/client-services-list/client-services-list.component';

import { ReservationDetailComponent } from './pages/reservation-detail/reservation-detail.component';

import { ErrorPageComponent } from './pages/error-page/error-page.component';
import { ReservationFormComponent } from './pages/reservation-form/reservation-form.component';
import { ReservationsListComponent } from './pages/reservations-list/reservations-list.component';
import { staffChatMatcher } from './utils/staff-chat-matcher';

export const routes: Routes = [
  // Los enlaces de correo se cargan en una pantalla propia bajo demanda.
  { path: 'account-email', loadComponent: () => import('./pages/account-email/account-email.component').then(m => m.AccountEmailComponent) },
  // Una sesión válida se dirige a su área salvo cuando el enlace solicita la landing pública.
  { path: '', pathMatch: 'full', canActivate: [homeRedirectGuard], component: LandingPageComponent },
  // La misma portada sin redirección: cualquier rol puede visitarla con su sesión y su ornamento.
  { path: 'hotel', component: LandingPageComponent },
  // El acceso y su integración Google se descargan al visitar /login, reduciendo el paquete inicial.
  { path: 'login', loadComponent: () => import('./pages/auth-page/auth-page.component').then(m => m.AuthPageComponent) },
  { path: 'services-catalog', component: ClientServicesListComponent },
  { path: 'services-catalog/:id', component: ClientServicesDetailComponent },
  { path: 'room-types/:id', component: RoomTypeDetailComponent },

  { path: 'profile', canActivate: [clientGuard], loadComponent: () => import('./pages/client-profile/client-profile.component').then(module => module.ClientProfileComponent) },
  { path: 'atlan-plus', canActivate: [clientGuard], loadComponent: () => import('./pages/atlan-plus/atlan-plus.component').then(module => module.AtlanPlusComponent) },
  // Los enlaces de Wompi emitidos antes del cambio conservan la referencia y el ID de la transacción.
  {
    path: 'payment-result',
    pathMatch: 'full',
    redirectTo: ({ queryParams }) => inject(Router)
      .createUrlTree(
        ['/profile'],
        { queryParams },
      ),
  },
  { path: 'profile/payments', canActivate: [clientGuard], component: ClientPaymentHistoryComponent },
  {
    path: 'profile/edit',
    canActivate: [clientGuard],
    component: ClientsFormComponent,
    data: { profile: true },
  },
  {
    path: 'book-now',
    canActivate: [clientGuard],
    loadComponent: () => import('./pages/book-now/book-now.component')
      .then((module) => module.BookNowComponent),
  },
  { path: 'reservation/:id/edit', canActivate: [clientGuard], component: ReservationFormComponent },
  { path: 'reservation/:id', canActivate: [clientGuard], component: ReservationDetailComponent },
  // Pantallas de error (400, 403, 404, 500 y 503). Las páginas llegan a ellas sin cambiar la URL.
  { path: 'error/:code', component: ErrorPageComponent },

  // Páginas del administrador, igual que /admin/panel/{id} en la aplicación de Thymeleaf.
  {
    path: 'admin',
    canActivate: [adminGuard],
    canActivateChild: [adminGuard],
    children: [
      // Igual que recepción, el panel solo se descarga al abrir el área correspondiente.
      {
        path: '',
        loadComponent: () => import('./pages/admin-panel/admin-panel.component')
          .then((module) => module.AdminPanelComponent),
      },
      { path: 'control-time', loadComponent: () => import('./pages/control-time/control-time.component').then(module => module.ControlTimeComponent) },
      { path: 'accounting', loadComponent: () => import('./pages/accounting/accounting.component').then(module => module.AccountingComponent) },
      { path: 'room-types', component: RoomTypeTablePageComponent },
      { path: 'room-types/:id/edit', component: RoomTypeFormPageComponent },
      { path: 'room-types/:id', component: RoomTypeDetailComponent },
      { path: 'rooms', component: RoomsListComponent },
      { path: 'rooms/:id/edit', component: RoomsFormComponent },
      { path: 'rooms/:id', component: RoomsDetailComponent },
      { path: 'services', component: ServicesListComponent },
      { path: 'services/new', component: ServicesFormComponent },
      { path: 'services/:id/edit', component: ServicesFormComponent },
      { path: 'services/:id', component: ServicesDetailComponent },
      { path: 'administrators', component: AdministratorsListComponent },
      { path: 'administrators/new', component: AdministratorsFormComponent },
      {
        path: 'administrators/:id/edit',
        component: AdministratorsFormComponent,
      },
      { path: 'administrators/:id', component: AdministratorsDetailComponent },
      { path: 'operators', component: OperatorsListComponent },
      { path: 'operators/new', component: OperatorsFormComponent },
      { path: 'operators/:id/edit', component: OperatorsFormComponent },
      { path: 'operators/:id', component: OperatorsDetailComponent },
      // Janitors y laborers. Se cargan aparte para no crecer el bundle inicial.
      { path: 'workers', loadComponent: () => import('./pages/workers-list/workers-list.component').then(module => module.WorkersListComponent) },
      { path: 'workers/new', loadComponent: () => import('./pages/workers-form/workers-form.component').then(module => module.WorkersFormComponent) },
      { path: 'workers/:id/edit', loadComponent: () => import('./pages/workers-form/workers-form.component').then(module => module.WorkersFormComponent) },
      { path: 'workers/:id', loadComponent: () => import('./pages/workers-detail/workers-detail.component').then(module => module.WorkersDetailComponent) },
      { path: 'reservations', component: ReservationsListComponent },
      { path: 'reservations/:id/edit', component: ReservationFormComponent },
      { path: 'reservations/:id', component: ReservationDetailComponent },
      { path: 'clients', component: ClientsListComponent },
      { path: 'clients/new', component: ClientsFormComponent },
      { path: 'clients/:id/edit', component: ClientsFormComponent },
      { path: 'clients/:id', component: ClientsDetailComponent },
      // Chat con los operarios a cargo: lista y conversación en una sola ruta. Se carga aparte.
      {
        matcher: staffChatMatcher,
        loadComponent: () => import('./pages/staff-chat/staff-chat.component').then(module => module.StaffChatComponent),
      },
      // Dentro del área, las pantallas de error conservan la barra de administración.
      { path: 'error/:code', component: ErrorPageComponent },
      { path: '**', component: ErrorPageComponent, data: { code: 404 } },
    ],
  },
  {
    path: 'operator',
    canActivate: [operatorGuard],
    canActivateChild: [operatorGuard],
    children: [
      // El tablero es el inicio del operario, como el panel del administrador. Se carga aparte
      // porque comparte la tabla de habitaciones con el portal del trabajador.
      { path: '', loadComponent: () => import('./pages/front-desk/front-desk.component').then(module => module.FrontDeskComponent) },
      // El guard del área permite al operador abrir su perfil. El servidor verifica la titularidad.
      {
        path: 'profile',
        component: OperatorsDetailComponent,
      },
      { path: 'reservations', component: ReservationsListComponent },
      { path: 'reservations/:id/edit', component: ReservationFormComponent },
      { path: 'reservations/:id', component: ReservationDetailComponent },
      { path: 'clients', component: ClientsListComponent },
      { path: 'clients/new', component: ClientsFormComponent },
      { path: 'clients/:id/edit', component: ClientsFormComponent },
      { path: 'clients/:id', component: ClientsDetailComponent },
      // Chat con el administrador a cargo. El operario tiene una sola conversación: la suya.
      { path: 'messages', loadComponent: () => import('./pages/staff-chat/staff-chat.component').then(module => module.StaffChatComponent) },
      { path: 'error/:code', component: ErrorPageComponent },
      { path: '**', component: ErrorPageComponent, data: { code: 404 } },
    ],
  },
  // Portal del janitor (limpieza) y del laborer (mantenimiento): una sola página con sus habitaciones.
  {
    path: 'worker',
    canActivate: [workerGuard],
    canActivateChild: [workerGuard],
    children: [
      { path: '', loadComponent: () => import('./pages/worker-board/worker-board.component').then(module => module.WorkerBoardComponent) },
      { path: 'error/:code', component: ErrorPageComponent },
      { path: '**', component: ErrorPageComponent, data: { code: 404 } },
    ],
  },
  // Una dirección que no existe muestra la pantalla 404 en vez de volver a la landing en silencio.
  { path: '**', component: ErrorPageComponent, data: { code: 404 } },
];
