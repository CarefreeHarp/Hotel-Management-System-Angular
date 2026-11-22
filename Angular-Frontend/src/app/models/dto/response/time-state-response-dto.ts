import { DecorationMotif } from './decoration-response-dto';

export interface TimeStateDTO {
  currentDateTime: string;
  targetDateTime?: string;
  advancing: boolean;
  progress: number;
  error?: string;
  // Festividad pública de la fecha hotelera. Falta en un día ordinario.
  holiday?: DecorationMotif;
}
