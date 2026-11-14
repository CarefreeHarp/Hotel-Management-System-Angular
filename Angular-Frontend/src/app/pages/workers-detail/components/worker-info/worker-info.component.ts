import { Component, Input, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { ButtonComponent } from '../../../../components/button/button.component';
import { StaffAvatarComponent } from '../../../../components/staff-avatar/staff-avatar.component';
import { WorkerDTO } from '../../../../models/dto/response/worker-dto';
import { basePath } from '../../../../utils/base-path';

@Component({
  selector: 'app-worker-info',
  imports: [RouterLink, ButtonComponent, StaffAvatarComponent, TranslocoPipe],
  templateUrl: './worker-info.component.html',
  styleUrl: './worker-info.component.scss',
})
export class WorkerInfoComponent {
  @Input({ required: true }) worker?: WorkerDTO;
  private readonly route = inject(ActivatedRoute);
  get base(): string {
    return basePath(this.route);
  }
}
