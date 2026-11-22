import { AsyncPipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { OptimizedImageDirective } from '../../../../directives/optimized-image.directive';
import { DecorationMotif } from '../../../../models/dto/response/decoration-response-dto';
import { DecorationService } from '../../../../services/decoration.service';

// Mismos nombres de archivo que los PNG de los PDF en el backend.
const ORNAMENT_FILES: Record<DecorationMotif, string> = {
  BIRTHDAY: 'birthday',
  HALLOWEEN: 'halloween',
  CHRISTMAS: 'christmas',
  NEW_YEAR: 'new-year',
};

@Component({
  selector: 'app-hero',
  imports: [OptimizedImageDirective, TranslocoPipe, AsyncPipe],
  templateUrl: './hero.component.html',
  styleUrl: './hero.component.scss',
})
export class HeroComponent {
  // La marca se muestra igual en todos los idiomas.
  hotelName: string = 'Atlan Suites';
  // Festividad pública sin sesión; con sesión, el motivo de la cuenta (su cumpleaños primero).
  readonly motif$ = inject(DecorationService).motif$;

  ornamentSource(motif: DecorationMotif): string {
    return `/images/ornaments/${ORNAMENT_FILES[motif]}.svg`;
  }
}
