import { WorkerType } from '../../enums/worker-type';

export interface WorkerUpdateRequestDTO {
  name: string;
  lastName: string;
  email: string;
  type: WorkerType;
}

export interface WorkerCreateRequestDTO extends WorkerUpdateRequestDTO {
  password: string;
}
