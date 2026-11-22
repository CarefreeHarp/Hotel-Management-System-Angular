import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PublicReviewsDTO } from '../models/dto/response/public-reviews-dto';

/** Reseñas públicas. Las calificaciones se envían desde la reserva con ReservationService.rate. */
@Injectable({ providedIn: 'root' })
export class RatingService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/ratings';

  // Promedio y total de todas las calificaciones, y las seis más recientes con comentario.
  publicReviews(): Observable<PublicReviewsDTO> {
    return this
      .http
      .get<PublicReviewsDTO>(`${this.apiUrl}/public`);
  }
}
