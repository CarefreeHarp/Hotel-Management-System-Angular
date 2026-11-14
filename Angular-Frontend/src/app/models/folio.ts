import type { FolioStatus } from './enums/folio-status';
import type { FolioConcept } from './enums/folio-concept';
import type { Reservation } from './reservation';
import type { SubscriptionDetailDTO } from './dto/response/subscription-response-dto';

export interface Folio {
  folioId: number;
  reservation?: Reservation;
  subscription?: Pick<SubscriptionDetailDTO, 'renewalDate' | 'status'>;
  billingClientId?: number;
  concept: FolioConcept;
  billingDate?: string;
  total: number;
  status: FolioStatus;
  issuedAt: string;
}
