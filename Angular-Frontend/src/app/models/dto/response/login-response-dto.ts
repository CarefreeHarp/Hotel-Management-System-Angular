/** Contrato compartido por el acceso tradicional unificado. */
export interface LoginResponseDTO {
  token: string;
  preferredLanguage: string;
  roles: string[];
  name: string;
  clientId?: number;
  adminId?: number;
  operatorId?: number;
  workerId?: number;
}

