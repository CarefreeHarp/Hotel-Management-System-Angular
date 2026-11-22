import { Component, Input, Output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Subject } from 'rxjs';
import { RoomToPrepareDTO } from '../../../../models/dto/response/front-desk-response-dto';

/**
 * Habitaciones en limpieza o mantenimiento. Las que esperan una llegada vienen primero desde el backend.
 * La usan el tablero del operario y el portal del trabajador, que cambia el título y el texto sin filas.
 */
@Component({
  selector: 'app-front-desk-rooms',
  imports: [TranslocoPipe],
  templateUrl: './front-desk-rooms.component.html',
  styleUrl: './front-desk-rooms.component.scss',
})
export class FrontDeskRoomsComponent {
  @Input({ required: true }) rooms: RoomToPrepareDTO[] = [];
  @Input() busy = false;
  // Habitaciones que cambiaron con el último aviso de recepción (clave room-roomId). Se resaltan un instante.
  @Input() updated: ReadonlySet<string> | undefined;
  // Claves de traducción del título de la tabla y del mensaje cuando no hay habitaciones.
  @Input() captionKey = 'frontDesk.rooms.title';
  @Input() emptyKey = 'frontDesk.rooms.empty';
  protected readonly markReadySubject = new Subject<RoomToPrepareDTO>();
  @Output('markReady') readonly markReady$ = this
    .markReadySubject
    .asObservable();
}
