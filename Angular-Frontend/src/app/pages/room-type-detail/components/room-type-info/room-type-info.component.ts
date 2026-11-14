import { CurrencyPipe } from '@angular/common';
import { Component, Input, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { ButtonComponent } from '../../../../components/button/button.component';
import { OptimizedImageDirective } from '../../../../directives/optimized-image.directive';
import { RoomTypeDetailDTO } from '../../../../models/dto/response/room-type-detail-dto';
import { basePath, isAdminArea } from '../../../../utils/base-path';


@Component({
  selector: 'app-room-type-info',
  imports: [OptimizedImageDirective, CurrencyPipe, RouterLink, ButtonComponent, TranslocoPipe],
  templateUrl: './room-type-info.component.html',
  styleUrl: './room-type-info.component.scss',
})
export class RoomTypeInfoComponent {
  @Input({ required: true }) roomType?: RoomTypeDetailDTO;
  private readonly route = inject(ActivatedRoute);
  get base(): string {
    return basePath(this.route);
  }
  readonly adminArea = isAdminArea(this.route);
}
