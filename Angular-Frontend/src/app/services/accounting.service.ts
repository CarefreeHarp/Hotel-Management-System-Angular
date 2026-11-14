import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { AccountingDashboardDTO } from '../models/dto/response/accounting-response-dto';
import { AccountingFilters } from '../models/accounting';

@Injectable({ providedIn: 'root' })
export class AccountingService {
  private readonly http = inject(HttpClient);

  /** Pide solo agregados ya calculados por el backend, nunca listas completas de reservas o movimientos. */
  getDashboard(filters: AccountingFilters): Observable<AccountingDashboardDTO> {
    return this
      .http
      .get<AccountingDashboardDTO>(
      'http://localhost:8080/accounting',
      {
        params: { ...filters },
      },
    );
  }
}
