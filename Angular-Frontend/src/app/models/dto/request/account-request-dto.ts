export interface EmailRequestDTO { email: string }
export interface VerificationRequestDTO { token: string }
export interface PasswordResetRequestDTO {
  token: string;
  password: string
}
export interface GoogleProfileRequestDTO { credential: string }
export interface GoogleLoginRequestDTO extends GoogleProfileRequestDTO {
  name?: string;
  lastName?: string;
  nationalId?: string;
  phone?: string;
  birthdayMonth?: number;
  birthdayDay?: number;
  countryCode?: string;
}
export interface AdvanceTimeRequestDTO { destination: string }
// Las credenciales viajan en el cuerpo de POST y no en la URL.
export interface LoginRequestDTO {
  email: string;
  password: string
}
