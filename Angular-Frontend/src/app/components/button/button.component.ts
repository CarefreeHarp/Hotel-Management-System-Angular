import { Component, Input } from '@angular/core';

// Se usa sobre un <a> o <button>: <a appButton variant="secondary">.
@Component({
  selector: 'a[appButton], button[appButton]',
  templateUrl: './button.component.html',
  styleUrl: './button.component.scss',
  host: {
    '[class.is-create]': 'create',
    '[class.is-action]': "create || variant === 'action'",
    '[class.is-secondary]': "variant === 'secondary'",
    '[class.is-danger]': "variant === 'danger'",
  },
})
export class ButtonComponent {
  @Input() create = false;
  // La variante de acción comparte la apariencia del botón de creación sin agregar su icono.
  @Input() variant: 'primary' | 'secondary' | 'danger' | 'action' = 'primary';
}
