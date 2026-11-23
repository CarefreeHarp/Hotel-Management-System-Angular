import { Component, DestroyRef, inject, Input, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ValidationErrors } from '@angular/forms';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { DAYS_IN_MONTH } from '../../utils/birthday';
import { FormFieldComponent } from '../form-field/form-field.component';

/**
 * Cumpleaños opcional (mes y día) para el registro y la edición del perfil.
 * Recibe los dos controles del formulario padre y les agrega la regla "los dos o ninguno".
 */
@Component({
  selector: 'app-birthday-fields',
  imports: [FormFieldComponent, TranslocoPipe],
  templateUrl: './birthday-fields.component.html',
  styleUrl: './birthday-fields.component.scss',
})
export class BirthdayFieldsComponent implements OnInit {
  @Input({ required: true }) month!: FormControl<string>;
  @Input({ required: true }) day!: FormControl<string>;
  @Input() submitted = false;
  // Prefijo de los id: la página de acceso y el formulario de perfil no deben repetirlos.
  @Input() idPrefix = 'birthday';
  private readonly destroyRef = inject(DestroyRef);
  private readonly language = inject(TranslocoService).getActiveLang();
  protected readonly messages = {
    birthdayIncomplete: 'birthdayField.incomplete',
  };

  // Nombres de los meses en el idioma activo, sin depender de los datos de localización de Angular.
  readonly monthOptions = [
    { value: '', label: '—' },
    ...DAYS_IN_MONTH.map((_, index) => ({
      value: String(index + 1),
      label: new Intl.DateTimeFormat(this.language, { month: 'long', timeZone: 'UTC' })
        .format(Date.UTC(2000, index, 1)),
    })),
  ];

  // Los días dependen del mes elegido. Sin mes se ofrecen los 31.
  get dayOptions(): { value: string; label: string }[] {
    const month = Number(this.month.value);
    const total = month ? DAYS_IN_MONTH[month - 1]! : 31;
    return [
      { value: '', label: '—' },
      ...Array.from({ length: total }, (_, index) => ({ value: String(index + 1), label: String(index + 1) })),
    ];
  }

  ngOnInit(): void {
    // Cada control marca el error cuando él falta y el otro está elegido.
    this.month.addValidators((): ValidationErrors | null => !this.month.value && this.day.value ? { birthdayIncomplete: true } : null);
    this.day.addValidators((): ValidationErrors | null => !this.day.value && this.month.value ? { birthdayIncomplete: true } : null);
    this.month.updateValueAndValidity({ emitEvent: false });
    this.day.updateValueAndValidity({ emitEvent: false });
    this
      .month
      .valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((month) => {
        // Al pasar a un mes más corto, un día que ya no existe vuelve a quedar sin elegir.
        if (month && Number(this.day.value) > DAYS_IN_MONTH[Number(month) - 1]!) {
          this.day.setValue('');
        }
        this.day.updateValueAndValidity({ emitEvent: false });
      });
    this
      .day
      .valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.month.updateValueAndValidity({ emitEvent: false }));
  }
}
