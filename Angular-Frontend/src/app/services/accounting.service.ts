import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { AccountingDashboardDTO } from '../models/dto/response/accounting-response-dto';
import { AccountingFilters } from '../models/accounting';

@Injectable({ providedIn: 'root' })
export class AccountingService {
  private readonly http = inject(HttpClient);

  /** Descarga el informe del período aplicado, sin exponer datos de tarjeta. */
  downloadPdf(
    dashboard: AccountingDashboardDTO,
    charts: string[]
  ): Observable<Blob> {
    return this.http.post(
      `${BACKEND_ORIGIN}/accounting/pdf`,
      {
        from: dashboard.from,
        to: dashboard.to,
        financial: dashboard.financial,
        stays: dashboard.stays,
        charts,
      },
      { responseType: 'blob' }
    );
  }

  /** Pide solo agregados ya calculados por el backend, nunca listas completas de reservas o movimientos. */
  getDashboard(filters: AccountingFilters): Observable<AccountingDashboardDTO> {
    return this
      .http
      .get<AccountingDashboardDTO>(
      `${BACKEND_ORIGIN}/accounting`,
      {
        params: { ...filters },
      },
    );
  }
}
