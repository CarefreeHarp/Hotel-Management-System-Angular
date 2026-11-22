export interface Client {
  clientId: number;
  name: string;
  lastName: string;
  nationalId: string;
  phone: string;
  email: string;
  password: string;
  profilePhoto?: string;
  // País de origen (ISO 3166-1 alfa-2). ZZ significa «sin informar».
  countryCode?: string;
}
