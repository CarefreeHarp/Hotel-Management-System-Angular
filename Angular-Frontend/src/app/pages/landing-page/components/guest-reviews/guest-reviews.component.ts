import { AsyncPipe, DatePipe, DecimalPipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { catchError, map, Observable, of, startWith } from 'rxjs';
import { SkeletonComponent } from '../../../../components/skeleton/skeleton.component';
import { PublicReviewsDTO } from '../../../../models/dto/response/public-reviews-dto';
import { RatingService } from '../../../../services/rating.service';

// Estado de la sección para la plantilla: cargando, con datos o con error.
type ReviewsState =
  | { status: 'loading' }
  | { status: 'ready'; summary: PublicReviewsDTO }
  | { status: 'error' };

/**
 * Reseñas de los huéspedes en la landing. El promedio cuenta todas las calificaciones y las tarjetas
 * muestran las más recientes con comentario, sin filtrar por puntuación. La landing la carga al
 * acercarse a la sección con @defer, así no pesa en la carga inicial.
 */
@Component({
  selector: 'app-guest-reviews',
  imports: [AsyncPipe, DatePipe, DecimalPipe, SkeletonComponent, TranslocoPipe],
  templateUrl: './guest-reviews.component.html',
  styleUrl: './guest-reviews.component.scss',
})
export class GuestReviewsComponent {
  private readonly ratings = inject(RatingService);
  readonly stars = [1, 2, 3, 4, 5];
  // Estado antes de la primera emisión: async entrega null hasta suscribirse.
  readonly loading: ReviewsState = { status: 'loading' };

  readonly state$: Observable<ReviewsState> = this
    .ratings
    .publicReviews()
    .pipe(
    map((summary): ReviewsState => ({ status: 'ready', summary })),
    // Un fallo deja el resto de la landing intacto y muestra solo el aviso de esta sección.
    catchError(() => of<ReviewsState>({ status: 'error' })),
    startWith<ReviewsState>({ status: 'loading' }),
  );

  /**
   * Estrellas llenas del resumen: el promedio redondeado a la estrella más cercana, con los empates
   * hacia abajo para no mostrar cinco estrellas con un 4,5. La cifra exacta va al lado.
   */
  filled(average: number, star: number): boolean {
    return star <= Math.ceil(average - 0.5);
  }
}
