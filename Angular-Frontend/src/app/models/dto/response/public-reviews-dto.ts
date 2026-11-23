// Reseña pública de la landing. guestName falta si el cliente se eliminó; roomTypeName, si la reserva no tenía habitación.
export interface PublicReviewDTO {
  guestName?: string;
  score: number;
  comment: string;
  stayDate: string;
  roomTypeName?: string;
  createdAt: string;
}

// average falta cuando todavía no hay calificaciones.
export interface PublicReviewsDTO {
  average?: number;
  count: number;
  reviews: PublicReviewDTO[];
}
