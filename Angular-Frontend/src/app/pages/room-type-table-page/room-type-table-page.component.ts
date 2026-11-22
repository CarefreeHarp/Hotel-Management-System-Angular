import { CommonModule } from '@angular/common';
import { Component, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { EMPTY, Observable, Subject, catchError, switchMap, tap } from 'rxjs';
import { AdminHeaderComponent } from '../../components/admin-header/admin-header.component';
import { HeaderComponent } from '../../components/header/header.component';
import { SkeletonComponent } from '../../components/skeleton/skeleton.component';
import { RoomTypeListDTO } from '../../models/dto/response/room-type-list-dto';
import { RoomTypeService } from '../../services/room-type.service';
import { isAdminArea } from '../../utils/base-path';
import { errorPageCode, showErrorPage } from '../../utils/error-page';
import { RoomTypeTableComponent } from './components/room-type-table/room-type-table.component';

@Component({
  selector: 'app-room-type-table-page',
  imports: [
    SkeletonComponent,
    CommonModule,
    HeaderComponent,
    AdminHeaderComponent,
    RoomTypeTableComponent,
    TranslocoPipe,
  ],
  templateUrl: './room-type-table-page.component.html',
  styleUrl: './room-type-table-page.component.scss',
})
export class RoomTypeTablePageComponent implements OnInit {
  private readonly loadSubject = new Subject<void>();
  private roomTypeService = inject(RoomTypeService);
  // La misma página se usa en el sitio público y en /admin/room-types.
  readonly adminArea = isAdminArea(inject(ActivatedRoute));

  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  isLoading = true;
  roomTypes: RoomTypeListDTO[] = [];
  constructor() {
    // La recarga sustituye la lectura anterior.
    this
      .loadSubject
      .pipe(
      switchMap(() => this.loadRecords()),
      takeUntilDestroyed(),
    )
      .subscribe();

  }

  ngOnInit(): void {
    this.loadRoomTypes();
  }

  loadRoomTypes(): void {
    this
      .loadSubject
      .next();
  }

  private loadRecords(): Observable<unknown> {
    this.isLoading = true;
    return this
      .roomTypeService
      .getAll()
      .pipe(
      tap((data) => {
        this.roomTypes = data;
        this.isLoading = false;
      }),
      catchError((error: unknown) => {
        showErrorPage(this.router, this.route, errorPageCode(error));
        return EMPTY;
      }),
    );
  }
}
