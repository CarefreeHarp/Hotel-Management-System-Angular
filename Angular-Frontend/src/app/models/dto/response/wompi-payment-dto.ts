export interface RoomHoldDTO {
  roomId: number;
  floor: number;
  expiresAt: string;
}

export interface WompiCheckoutDTO {
  url: string;
  expiresAt: string;
}

export interface WompiCardConfigDTO {
  publicKey: string;
  apiUrl: string;
  acceptanceToken: string;
  termsUrl: string;
  personalDataToken: string;
  privacyUrl: string;
}

export type WompiPaymentStatus =
  | 'OPEN'
  | 'QUEUED'
  | 'PENDING'
  | 'APPROVED'
  | 'DECLINED'
  | 'REFUND_REQUIRED'
  | 'REFUND_SUBMITTED'
  | 'REFUNDED'
  | 'REFUND_REVIEW';

export interface WompiPaymentResultDTO {
  reference: string;
  status: WompiPaymentStatus;
  reservationId: number | null;
}
