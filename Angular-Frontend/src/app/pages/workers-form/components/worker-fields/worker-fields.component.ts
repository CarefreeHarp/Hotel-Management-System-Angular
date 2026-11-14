import { Component, Input } from '@angular/core';
import { ReactiveFormsModule } from '@angular/forms';
import { TranslocoPipe } from '@jsverse/transloco';
import { FormFieldComponent } from '../../../../components/form-field/form-field.component';
import { WorkerType } from '../../../../models/enums/worker-type';
import { WORKER_MESSAGES } from '../../../../utils/form-messages';
import type { WorkersFormComponent } from '../../workers-form.component';

@Component({
  selector: 'app-worker-fields',
  imports: [ReactiveFormsModule, FormFieldComponent, TranslocoPipe],
  templateUrl: './worker-fields.component.html',
  styleUrl: './worker-fields.component.scss',
})
export class WorkerFieldsComponent {
  @Input({ required: true }) form?: WorkersFormComponent['form'];
  @Input() submitted = false;
  @Input() isCreateMode = true;

  protected readonly messages = WORKER_MESSAGES;
  protected readonly types = Object.values(WorkerType);

  // El selector de tipo usa la misma regla de visibilidad de errores que los demás campos.
  get typeInvalid(): boolean {
    const type = this
      .form
      ?.controls
      .type;
    return !!type && type.invalid && (type.touched || this.submitted);
  }
}
