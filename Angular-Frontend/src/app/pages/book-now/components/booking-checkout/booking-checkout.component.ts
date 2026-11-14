import { AtlanBenefitComponent } from '../../../../components/atlan-benefit/atlan-benefit.component';
import { CurrencyPipe } from '@angular/common';
import { Component, Input, Output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Subject } from 'rxjs';
import { BookingQuoteDTO } from '../../../../models/dto/response/booking-response-dto';
@Component({
  selector: 'app-booking-checkout',
  imports: [AtlanBenefitComponent, CurrencyPipe, TranslocoPipe],
  templateUrl: './booking-checkout.component.html',
  styleUrl: './booking-checkout.component.scss',
})
export class BookingCheckoutComponent {
  @Input({ required: true }) quote: BookingQuoteDTO | undefined;
  @Input() busy = false;
  protected readonly payLaterSubject = new Subject<void>();
  @Output('payLater') readonly payLater$ = this
    .payLaterSubject
    .asObservable();
  protected readonly payNowSubject = new Subject<void>();
  @Output('payNow') readonly payNow$ = this
    .payNowSubject
    .asObservable();
}
