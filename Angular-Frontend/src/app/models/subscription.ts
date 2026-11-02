import type { FolioConcept } from './enums/folio-concept';

export interface SubscriptionDetail {
  subscriptionId: number;
  clientId: number;
  renewalDate: string;
  status: 'UP_TO_DATE' | 'DELAYED';
  price: number;
  cancellationAt?: string;
}

export interface SubscriptionReceipt {
  folioId: number;
  concept: FolioConcept;
  billingDate: string;
  total: number;
  status: string;
  payments: SubscriptionAttempt[];
}

export interface SubscriptionAttempt {
  paymentId: number;
  amount: number;
  status: 'APPROVED' | 'REJECTED' | 'PENDING';
  paidAt: string;
}

export const ATLAN_PLUS_PRICE = 1_000_000;
