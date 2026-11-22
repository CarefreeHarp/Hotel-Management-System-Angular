import { CurrencyPipe } from '@angular/common';
import { Component, Input, Output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Subject } from 'rxjs';
import { ButtonComponent } from '../../../../components/button/button.component';
import { BookingFloorRoomDTO } from '../../../../models/dto/response/booking-response-dto';

import { FloorCarouselComponent, FloorOption } from '../floor-carousel/floor-carousel.component';

type RoomPosition = 'north-west' | 'north-east' | 'east' | 'south-east' | 'south-west' | 'west' | 'west-wing' | 'east-wing' | 'west-guest' | 'east-guest';

// El orden asigna los números físicos de cada piso a posiciones del plano. Las escaleras y los ascensores conservan sus ejes.
const ROOM_POSITIONS: Readonly<Record<number, readonly RoomPosition[]>> = {
  40: ['north-west', 'north-east', 'east', 'south-east', 'south-west', 'west'],
  41: ['west', 'north-west', 'north-east', 'east', 'south-east', 'south-west'],
  42: ['north-east', 'east', 'south-east', 'south-west', 'west', 'north-west'],
  43: ['east', 'north-east', 'north-west', 'west', 'south-west', 'south-east'],
  44: ['north-west', 'north-east', 'east', 'south-west', 'south-east', 'west'],
  45: ['west', 'south-west', 'north-west', 'north-east', 'east', 'south-east'],
  46: ['south-east', 'east', 'north-east', 'north-west', 'west', 'south-west'],
  47: ['west-wing', 'east-wing', 'east-guest', 'west-guest'],
  48: ['east-wing', 'west-wing', 'west-guest', 'east-guest'],
  49: ['west-wing', 'east-wing', 'east-guest', 'west-guest'],
  50: ['west-wing', 'east-wing'],
};

@Component({
  selector: 'app-booking-floor',
  imports: [
    ButtonComponent,
    CurrencyPipe,
    FloorCarouselComponent,
    TranslocoPipe,
  ],
  templateUrl: './booking-floor.component.html',
  styleUrls: [
    './booking-floor.component.scss',
    './room-type-dialog.scss',
  ],
})
export class BookingFloorComponent {
  @Input({ required: true }) rooms: BookingFloorRoomDTO[] = [];
  @Input({ required: true }) selectedTypeId = 0;
  @Input() previousRoomId: number | undefined;
  @Input() selectedFloor: number | undefined;

  pickedFloor?: number;
  selectedRoom: BookingFloorRoomDTO | undefined;
  pendingRoom: BookingFloorRoomDTO | undefined;
  private readonly selectedSubject = new Subject<BookingFloorRoomDTO | undefined>();
  @Output() readonly selected = this.selectedSubject.asObservable();

  get floors(): number[] {
    return [...new Set(this.rooms.map((room) => room.floor))];
  }

  get floorOptions(): FloorOption[] {
    return this.floors.map(level => ({
      level,
      available: this.countMatching(level),
    }));
  }

  get floor(): number | undefined {
    return this.pickedFloor ?? this.selectedFloor ?? this.rooms.find(room => room.heldByClient)?.floor ?? this.floors.find((floor) => this.countMatching(floor) > 0) ?? this.floors[0];
  }

  get floorRooms(): BookingFloorRoomDTO[] {
    return this.rooms.filter((room) => room.floor === this.floor);
  }

  // La categoría depende del tipo original de la reserva. La disponibilidad
  // determina si cada habitación se puede elegir, pero no cambia su grupo.
  roomGroups(rooms: BookingFloorRoomDTO[]) {
    return [
      {
        label: 'booking.floor.matching',
        rooms: rooms.filter(room => room.roomTypeId === this.selectedTypeId),
      },
      {
        label: 'booking.floor.other',
        rooms: rooms.filter(room => room.roomTypeId !== this.selectedTypeId),
      },
    ];
  }

  roomPosition(room: BookingFloorRoomDTO): RoomPosition | undefined {
    const roomIndex = room.number % 100 - 1;
    return ROOM_POSITIONS[room.floor]?.[roomIndex];
  }

  get choice(): BookingFloorRoomDTO | undefined {
    return this.selectedRoom ?? this.floorRooms.find((room) =>
      (room.roomId === this.previousRoomId || room.heldByClient) && room.availability === 'AVAILABLE'
    );
  }

  get typeRate(): number | undefined {
    return this.rooms.find((room) => room.roomTypeId === this.selectedTypeId)?.nightlyPrice;
  }

  get canAssignAutomatically(): boolean {
    return this.rooms.some((room) =>
      room.roomTypeId === this.selectedTypeId && room.availability === 'AVAILABLE'
    );
  }

  countMatching(floor: number): number {
    return this.rooms.filter((room) =>
      room.floor === floor &&
      room.roomTypeId === this.selectedTypeId &&
      room.availability === 'AVAILABLE'
    ).length;
  }

  fixtureSlots(count: number | null): number[] {
    return Array.from({ length: count ?? 0 }, (_, index) => index);
  }

  chooseFloor(floor: number): void {
    this.pickedFloor = floor;
    this.selectedRoom = undefined;
  }

  chooseRoom(
    room: BookingFloorRoomDTO,
    dialog: HTMLDialogElement
  ): void {
    if (room.availability !== 'AVAILABLE' || room.roomId === this.choice?.roomId) {
      return;
    }
    if (room.roomTypeId === this.selectedTypeId) {
      this.selectedRoom = room;
      return;
    }

    // La selección vigente sigue activa hasta que el huésped acepte el cambio.
    // El diálogo nativo retiene el foco y se puede cerrar con Escape.
    this.pendingRoom = room;
    dialog.showModal();
  }

  confirmRoomTypeChange(dialog: HTMLDialogElement): void {
    if (this.pendingRoom) {
      this.selectedRoom = this.pendingRoom;
    }
    dialog.close();
  }

  continueWithRoom(room: BookingFloorRoomDTO): void {
    this.selectedSubject.next(room);
  }

  assignAutomatically(): void {
    this.selectedSubject.next(undefined);
  }
}
