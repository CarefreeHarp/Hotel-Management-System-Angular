import { FolioConcept } from '../../enums/folio-concept';

export interface SubscriptionDetailDTO {
  clientId: number;
  renewalDate: string;
  status: 'UP_TO_DATE' | 'DELAYED';
  price: number;
  cancellationAt?: string;
}

export interface SubscriptionReceiptDTO {
  folioId: number;
  concept: FolioConcept;
  billingDate: string;
  total: number;
  status: string;
  payments: AttemptDTO[];
}

export interface AttemptDTO {
  paymentId: number;
  amount: number;
  status: 'APPROVED' | 'REJECTED' | 'PENDING';
  paidAt: string;
}
