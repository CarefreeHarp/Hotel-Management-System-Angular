import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { GuestCountriesDTO } from '../models/dto/response/guest-countries-dto';

/** Países de origen de los huéspedes para el mapa público de la landing. */
@Injectable({ providedIn: 'root' })
export class GuestCountryService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${BACKEND_ORIGIN}/guest-countries`;

  // Ruta pública: la agrega Spring con las estancias CHECKED_IN y CHECKED_OUT.
  publicCountries(): Observable<GuestCountriesDTO> {
    return this
      .http
      .get<GuestCountriesDTO>(`${this.apiUrl}/public`);
  }
}
