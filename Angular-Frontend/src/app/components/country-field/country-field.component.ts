import { Component, inject, Input } from '@angular/core';
import { FormControl } from '@angular/forms';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { countryOptions } from '../../utils/countries';
import { FormFieldComponent } from '../form-field/form-field.component';

/**
 * País de origen opcional del cliente para el registro, Google y la edición del perfil.
 * Recibe el control del formulario padre; su valor es un código ISO de dos letras o ZZ («sin informar»).
 */
@Component({
  selector: 'app-country-field',
  imports: [FormFieldComponent, TranslocoPipe],
  templateUrl: './country-field.component.html',
})
export class CountryFieldComponent {
  @Input({ required: true }) control!: FormControl<string>;
  @Input() submitted = false;
  // Prefijo del id: la página de acceso y el formulario de perfil no deben repetirlo.
  @Input() fieldId = 'countryCode';
  private readonly transloco = inject(TranslocoService);

  // Nombres de los países en el idioma activo, ordenados con sus reglas. Cambiar de idioma recarga la página.
  readonly options = countryOptions(
    this.transloco.getActiveLang(),
    this.transloco.translate('countryField.unknown'),
  );
}
