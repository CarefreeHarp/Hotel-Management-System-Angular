import { Component, Input, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { ButtonComponent } from '../../../../components/button/button.component';
import { StaffAvatarComponent } from '../../../../components/staff-avatar/staff-avatar.component';
import { OperatorDTO } from '../../../../models/dto/response/operator-dto';
import { basePath } from '../../../../utils/base-path';

@Component({
  selector: 'app-operator-info',
  imports: [RouterLink, ButtonComponent, StaffAvatarComponent, TranslocoPipe],
  templateUrl: './operator-info.component.html',
  styleUrl: './operator-info.component.scss',
})
export class OperatorInfoComponent {
  @Input({ required: true }) operator?: OperatorDTO;
  private readonly route = inject(ActivatedRoute);
  readonly isOperatorProfile = basePath(this.route) === '/operator';
  get base(): string {
    return basePath(this.route);
  }
}
