export interface ClientUpdateRequestDTO {
  name: string;
  lastName: string;
  nationalId: string;
  phone: string;
  email: string;
  profilePhoto?: string;
}

export interface ClientCreateRequestDTO extends ClientUpdateRequestDTO {
  password: string;
}
