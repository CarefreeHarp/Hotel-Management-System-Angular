/** Cuerpo de error que devuelve el backend. */
export interface ApiErrorDTO {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path?: string;
  fieldErrors?: Record<string, string>;
}
