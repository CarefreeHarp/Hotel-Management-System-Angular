import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, Input, Output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Subject } from 'rxjs';
import { OptimizedImageDirective } from '../../../../directives/optimized-image.directive';
import { RoomTypeAvailabilityDTO } from '../../../../models/dto/response/booking-response-dto';
import { BookingStay } from '../../../../models/booking';
@Component({
  selector: 'app-booking-room-types',
  imports: [OptimizedImageDirective, CurrencyPipe, DatePipe, TranslocoPipe],
  templateUrl: './booking-room-types.component.html',
  styleUrl: './booking-room-types.component.scss',
})
export class BookingRoomTypesComponent {
  @Input({ required: true }) stay: BookingStay = {
    checkIn: '',
    checkOut: '',
    guests: 1,
  };
  protected readonly changeDatesSubject = new Subject<void>();
  @Output('changeDates') readonly changeDates$ = this
    .changeDatesSubject
    .asObservable();
  @Input({ required: true }) types: RoomTypeAvailabilityDTO[] = [];
  @Input() hasSubscription = false;
  protected readonly selectedSubject = new Subject<number>();
  @Output('selected') readonly selected$ = this
    .selectedSubject
    .asObservable();
}
