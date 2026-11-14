import type { WorkerType } from '../../enums/worker-type';

// Datos visibles de un trabajador: como WorkerDTO en el backend. La contraseña no llega.
export interface WorkerDTO {
  workerId: number;
  name: string;
  lastName: string;
  email: string;
  type: WorkerType;
}
