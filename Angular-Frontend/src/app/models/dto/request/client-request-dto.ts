export interface ClientUpdateRequestDTO {
  name: string;
  lastName: string;
  nationalId: string;
  phone: string;
  email: string;
  profilePhoto?: string;
  // Cumpleaños opcional: los dos o ninguno. Al editar, omitirlos borra el que estaba guardado.
  birthdayMonth?: number;
  birthdayDay?: number;
  // País de origen (ISO 3166-1 alfa-2). ZZ, o sin valor, es «sin informar».
  countryCode: string;
}

export interface ClientCreateRequestDTO extends ClientUpdateRequestDTO {
  password: string;
}
