// Detalle, formulario y perfil de un cliente: todo menos la contraseña, como ClientDetailDTO en el backend.
export interface ClientDetailDTO {
  clientId: number;
  name: string;
  lastName: string;
  nationalId: string;
  phone: string;
  email: string;
  profilePhoto?: string;
  birthdayMonth?: number;
  birthdayDay?: number;
  // País de origen (ISO 3166-1 alfa-2). ZZ significa «sin informar».
  countryCode: string;
}
