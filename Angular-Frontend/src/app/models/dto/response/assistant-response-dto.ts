// Cotización real de BookingService en el último turno. El precio y «Continuar reserva» salen de aquí,
// nunca del texto del modelo.
export interface AssistantSelectionDTO {
  roomTypeId: number;
  roomTypeName: string;
  mainPhoto?: string;
  checkIn: string;
  checkOut: string;
  guests: number;
  nights: number;
  services: { serviceId: number; name: string; price: number }[];
  subtotal: number;
  total: number;
  discountApplied: boolean;
}

// reply puede llegar vacío si el modelo no respondió con texto; selection falta si no hubo cotización.
export interface AssistantChatResponseDTO {
  reply: string;
  selection?: AssistantSelectionDTO;
}
