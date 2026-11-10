import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { translate } from '@jsverse/transloco';
import { Observable, catchError, map, throwError } from 'rxjs';
import { Client } from '../models/client';
import { AdministratorDTO } from '../models/dto/administrator-dto';
import { ClientDetailDTO } from '../models/dto/client-detail-dto';
import { OperatorDTO } from '../models/dto/operator-dto';
import { WorkerDTO } from '../models/dto/worker-dto';
import { WorkerType } from '../models/enums/worker-type';
import { apiErrorMessage } from '../utils/api-error';
import { AdministratorService } from './administrator.service';
import { ClientService } from './client.service';
import { OperatorService } from './operator.service';
import { WorkerService } from './worker.service';

export type UserRole = 'CLIENT' | 'ADMINISTRATOR' | 'OPERATOR' | 'WORKER';

export interface StaffUser {
  id: number;
  name: string;
  lastName?: string;
  email: string;
  role: 'ADMINISTRATOR' | 'OPERATOR' | 'WORKER';
  // Solo los trabajadores: JANITOR o LABORER.
  workerType?: WorkerType;
}

function adminToStaff(admin: AdministratorDTO): StaffUser {
  return {
    id: admin.adminId,
    name: admin.name,
    email: admin.email,
    role: 'ADMINISTRATOR',
  };
}

// Un 401 son credenciales incorrectas. Sin conexión o con el servidor caído se explica el motivo real.
// invalidCredentialsKey es la clave de traducción del mensaje para el 401.
function loginError(error: unknown, invalidCredentialsKey: string): Error {
  // El servidor distingue una contraseña incorrecta de un correo pendiente de confirmación.
  if (error instanceof HttpErrorResponse && error.status === 403) return new Error(translate('emailAccount.unverified'));
  return new Error(
    error instanceof HttpErrorResponse && error.status === 401
      ? translate(invalidCredentialsKey)
      : apiErrorMessage(error, 'auth.errors.signInFailed'),
  );
}

function operatorToStaff(operator: OperatorDTO): StaffUser {
  return {
    id: operator.operatorId,
    name: operator.name,
    lastName: operator.lastName,
    email: operator.email,
    role: 'OPERATOR',
  };
}

function workerToStaff(worker: WorkerDTO): StaffUser {
  return {
    id: worker.workerId,
    name: worker.name,
    lastName: worker.lastName,
    email: worker.email,
    role: 'WORKER',
    workerType: worker.type,
  };
}

// Pasa al siguiente tipo de cuenta solo cuando el anterior respondió 401 (credenciales no encontradas).
function isUnauthorized(error: unknown): boolean {
  return error instanceof HttpErrorResponse && error.status === 401;
}

@Injectable({
  providedIn: 'root',
})
export class AuthService {
  private readonly clientService = inject(ClientService);
  private readonly adminService = inject(AdministratorService);
  private readonly operatorService = inject(OperatorService);
  private readonly workerService = inject(WorkerService);

  /**
   * Comprueba las credenciales del cliente. El backend busca el correo, valida la contraseña
   * y devuelve el cliente. Su id es la que va en la URL del perfil.
   */
  loginClient(email: string, password: string): Observable<ClientDetailDTO> {
    return this.clientService
      .login(email.trim(), password)
      .pipe(
        catchError((error: unknown) =>
          throwError(() => loginError(error, 'auth.errors.invalidClient')),
        ),
      );
  }

  /**
   * Registra un nuevo cliente; el acceso se realiza después de confirmar su correo. El
   * backend revisa los campos y que el correo y el documento no estén
   * registrados. Su error HTTP llega intacto para mostrar cada campo rechazado.
   */
  registerClient(
    clientData: Omit<Client, 'clientId'>,
  ): Observable<void> {
    // No inicia sesión automáticamente: el correo debe verificarse mediante su enlace.
    return this.clientService.add(clientData);
  }

  /**
   * Comprueba las credenciales del personal: primero se prueba como administrador, si el
   * backend responde 401 como operador y, si vuelve a responder 401, como trabajador
   * (janitor o laborer). Otros errores no se reintentan.
   */
  loginStaff(email: string, password: string): Observable<StaffUser> {
    const trimmedEmail = email.trim();

    return this.adminService.login(trimmedEmail, password).pipe(
      map((admin) => adminToStaff(admin)),
      catchError((error: unknown) =>
        isUnauthorized(error)
          ? this.operatorService.login(trimmedEmail, password).pipe(
            map((operator) => operatorToStaff(operator)),
          )
          : throwError(() => error),
      ),
      catchError((error: unknown) =>
        isUnauthorized(error)
          ? this.workerService.login(trimmedEmail, password).pipe(
            map((worker) => workerToStaff(worker)),
          )
          : throwError(() => error),
      ),
      catchError((error: unknown) =>
        throwError(() => loginError(error, 'auth.errors.invalidStaff')),
      ),
    );
  }
}
