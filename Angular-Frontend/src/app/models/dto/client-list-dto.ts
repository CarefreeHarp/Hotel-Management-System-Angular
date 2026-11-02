// Fila de la tabla de clientes: mismos atributos que ClientListDTO en el backend.
export interface ClientListDTO {
  clientId: number;
  name: string;
  lastName: string;
  nationalId: string;
  email: string;
  phone: string;
  hasSubscription: boolean;
}
