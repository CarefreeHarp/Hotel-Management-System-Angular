import { AtlanBenefitComponent } from '../../../../components/atlan-benefit/atlan-benefit.component';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, Input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { OptimizedImageDirective } from '../../../../directives/optimized-image.directive';
import { BookingQuoteDTO } from '../../../../models/dto/response/booking-response-dto';
@Component({
  selector: 'app-booking-reservation-summary',
  imports: [AtlanBenefitComponent, CurrencyPipe, DatePipe, OptimizedImageDirective, TranslocoPipe],
  templateUrl: './booking-reservation-summary.component.html',
  styleUrl: './booking-reservation-summary.component.scss',
})
export class BookingReservationSummaryComponent {
  @Input({ required: true }) quote: BookingQuoteDTO | undefined;
}
