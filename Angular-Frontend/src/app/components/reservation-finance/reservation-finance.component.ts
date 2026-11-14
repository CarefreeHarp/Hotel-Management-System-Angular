import { AtlanBenefitComponent } from '../atlan-benefit/atlan-benefit.component';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, Input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { ReservationDetailDTO } from '../../models/dto/response/booking-response-dto';
import { CLIENT_SELF_SERVICE } from '../../models/booking';
@Component({
  selector: 'app-reservation-finance',
  imports: [AtlanBenefitComponent, CurrencyPipe, DatePipe, TranslocoPipe],
  templateUrl: './reservation-finance.component.html',
  styleUrl: './reservation-finance.component.scss',
})
export class ReservationFinanceComponent {
  @Input({ required: true }) detail: ReservationDetailDTO | undefined;
  readonly selfService = CLIENT_SELF_SERVICE;
}
