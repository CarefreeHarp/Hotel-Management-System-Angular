import { CurrencyPipe } from '@angular/common';
import { Component, Input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { FinancialSummaryDTO } from '../../../../models/dto/response/accounting-response-dto';

@Component({
  selector: 'app-accounting-overview',
  imports: [CurrencyPipe, TranslocoPipe],
  templateUrl: './accounting-overview.component.html',
  styleUrl: './accounting-overview.component.scss',
})
export class AccountingOverviewComponent {
  @Input({ required: true }) financial: FinancialSummaryDTO | undefined;
}
