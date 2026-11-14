import { AccountingFilters } from '../../accounting';

export interface FinancialSummaryDTO {
  payments: number;
  reservationPayments: number;
  subscriptionPayments: number;
  refunds: number;
  netCollected: number;
  outstanding: number;
}

export interface StaySummaryDTO {
  averageNights: number;
  averageGuests: number
}
export interface StatusCountDTO {
  status: string;
  reservations: number;
  percentage: number
}
export interface TrendPointDTO {
  date: string;
  reservations: number
}
export interface RoomRankingDTO {
  name: string;
  reservations: number;
  nights: number
}
export interface ServiceRankingDTO {
  name: string;
  quantity: number;
  value: number
}

export interface AccountingDashboardDTO extends AccountingFilters {
  financial: FinancialSummaryDTO;
  stays: StaySummaryDTO;
  statuses: StatusCountDTO[];
  trend: TrendPointDTO[];
  roomTypes: RoomRankingDTO[];
  services: ServiceRankingDTO[];
}
