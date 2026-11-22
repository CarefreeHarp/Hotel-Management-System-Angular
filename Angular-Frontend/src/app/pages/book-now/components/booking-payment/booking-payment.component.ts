import { CurrencyPipe } from '@angular/common';
import { Component, inject, Input, LOCALE_ID, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { translate, TranslocoPipe } from '@jsverse/transloco';
import { Subject } from 'rxjs';
import { MAX_PAYMENT, MIN_PAYMENT } from '../../../../models/booking';
import { BookingQuoteDTO } from '../../../../models/dto/response/booking-response-dto';
import { PAYMENT_MESSAGES } from '../../../../utils/form-messages';
import { hasMaxDecimals } from '../../../../utils/form-validators';
import { BookingReservationSummaryComponent } from '../booking-reservation-summary/booking-reservation-summary.component';

/** Valida el importe que se enviará al checkout de Wompi. */
@Component({
  selector: 'app-booking-payment',
  imports: [BookingReservationSummaryComponent, FormsModule, CurrencyPipe, TranslocoPipe],
  templateUrl: './booking-payment.component.html',
  styleUrl: './booking-payment.component.scss',
})
export class BookingPaymentComponent {
  private readonly currency = new CurrencyPipe(inject(LOCALE_ID));
  @Input() quote: BookingQuoteDTO | undefined;
  @Input() additionalPayment = false;
  @Input() balance = 0;
  @Input() busy = false;

  private readonly checkoutSubject = new Subject<number>();
  @Output('checkout') readonly checkout$ = this.checkoutSubject.asObservable();
  protected readonly payLaterSubject = new Subject<void>();
  @Output('payLater') readonly payLater$ = this.payLaterSubject.asObservable();

  amount: number | null = 0;
  amountError: string | undefined;
  amountTouched = false;
  submitted = false;

  @Input() set serverErrors(value: Record<string, string>) {
    this.amountError = value['amount'];
  }

  get payableTotal(): number {
    return this.additionalPayment ? this.balance : this.quote?.total ?? 0;
  }

  get minimumPayment(): number {
    return this.additionalPayment ? Math.min(MIN_PAYMENT, this.payableTotal) : MIN_PAYMENT;
  }

  ngOnInit(): void {
    this.amount = Math.min(this.payableTotal, MAX_PAYMENT);
  }

  get amountErrorMessage(): string | undefined {
    if (this.amountError) {
      return this.amountError;
    }
    const key = this.amountErrorKey;
    if ((!this.submitted && !this.amountTouched) || !key) {
      return undefined;
    }
    return translate(key, {
      minimum: this.currency.transform(this.minimumPayment, 'COP', 'symbol', '1.0-2'),
      total: this.currency.transform(this.payableTotal, 'COP', 'symbol', '1.0-2'),
    });
  }

  get amountErrorKey(): string | undefined {
    const messages = PAYMENT_MESSAGES.amount;
    const amount = this.amount;
    if (amount === null || !Number.isFinite(amount)) {
      return messages.required;
    }
    if (!hasMaxDecimals(amount, 2)) {
      return messages.decimals;
    }
    if (amount <= 0 || amount < this.minimumPayment || amount > this.payableTotal) {
      return 'booking.payment.amountRange';
    }
    return amount > MAX_PAYMENT ? messages.max : undefined;
  }

  submit(): void {
    this.submitted = true;
    const amount = this.amount;
    if ((this.quote || this.additionalPayment) && amount !== null && !this.amountErrorKey && !this.busy) {
      this.checkoutSubject.next(amount);
    }
  }
}
