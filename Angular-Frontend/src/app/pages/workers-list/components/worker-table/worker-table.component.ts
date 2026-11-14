import { Component, Input, Output, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { Subject } from 'rxjs';
import { StaffAvatarComponent } from '../../../../components/staff-avatar/staff-avatar.component';
import { WorkerDTO } from '../../../../models/dto/response/worker-dto';
import { basePath } from '../../../../utils/base-path';

@Component({
  selector: 'app-worker-table',
  imports: [RouterLink, StaffAvatarComponent, TranslocoPipe],
  templateUrl: './worker-table.component.html',
  styleUrl: './worker-table.component.scss',
})
export class WorkerTableComponent {
  @Input({ required: true }) workers: WorkerDTO[] = [];
  protected readonly deleteSubject = new Subject<WorkerDTO>();
  @Output('delete') readonly delete$ = this
    .deleteSubject
    .asObservable();
  private readonly route = inject(ActivatedRoute);
  get base(): string {
    return basePath(this.route);
  }
}
