import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { PanelCountsDTO } from '../models/dto/response/panel-counts-response-dto';

@Injectable({ providedIn: 'root' })
export class PanelService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${BACKEND_ORIGIN}/panel`;

  // El backend cuenta con SELECT COUNT(*): no se descargan los registros completos.
  getCounts(): Observable<PanelCountsDTO> {
    return this
      .http
      .get<PanelCountsDTO>(`${this.apiUrl}/counts`);
  }

  // El servidor restablece la base PostgreSQL y vuelve a cargar los datos iniciales.
  resetDatabase(): Observable<void> {
    return this.http.post<void>(
      `${this.apiUrl}/reset-database`,
      null
    );
  }
}
