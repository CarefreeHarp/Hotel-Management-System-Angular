import { CurrencyPipe } from '@angular/common';
import { Component, Input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';

/** Explica el precio original sin inferir el beneficio desde la suscripción actual del cliente. */
@Component({
  selector: 'app-atlan-benefit',
  imports: [CurrencyPipe, TranslocoPipe],
  templateUrl: './atlan-benefit.component.html',
  styleUrl: './atlan-benefit.component.scss',
})
export class AtlanBenefitComponent {
  @Input() applied = false;
  @Input() originalTotal = 0;
  // El perfil identifica el beneficio histórico. Los pasos de reserva mantienen la explicación del descuento.
  @Input() labelKey = 'atlanPlus.benefit';
}
