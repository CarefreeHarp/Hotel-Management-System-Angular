import { Component, inject, Input } from '@angular/core';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { OptimizedImageDirective } from '../../directives/optimized-image.directive';
import { ClientDetailDTO } from '../../models/dto/response/client-detail-dto';
import { countryName, UNKNOWN_COUNTRY } from '../../utils/countries';

@Component({
  selector: 'app-client-info',
  imports: [OptimizedImageDirective, TranslocoPipe],
  templateUrl: './client-info.component.html',
  styleUrl: './client-info.component.scss',
})
export class ClientInfoComponent {
  @Input({ required: true }) client: ClientDetailDTO | undefined;
  @Input() staff = false;
  private readonly transloco = inject(TranslocoService);

  /** Nombre del país en el idioma activo, o el texto «sin informar». */
  country(code: string | undefined): string {
    return !code || code === UNKNOWN_COUNTRY
      ? this.transloco.translate('countryField.unknown')
      : countryName(code, this.transloco.getActiveLang());
  }
}
