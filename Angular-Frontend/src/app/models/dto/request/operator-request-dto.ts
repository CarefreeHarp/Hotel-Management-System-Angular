export interface OperatorUpdateRequestDTO {
  name: string;
  lastName: string;
  email: string;
  admin: { adminId: number };
}

export interface OperatorCreateRequestDTO extends OperatorUpdateRequestDTO {
  password: string;
}
