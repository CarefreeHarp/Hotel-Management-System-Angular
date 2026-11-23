// Turno del asistente de reservas, igual que AssistantChatRequestDTO. El servidor no guarda la conversación.
export interface AssistantMessageDTO {
  role: 'user' | 'assistant';
  text: string;
}

// Última selección mostrada: solo da contexto al modelo, el servidor vuelve a cotizar antes de dar un precio.
export interface AssistantSelectionInputDTO {
  roomTypeId: number;
  checkIn: string;
  checkOut: string;
  guests: number;
  serviceIds: number[];
}

export interface AssistantChatRequestDTO {
  messages: AssistantMessageDTO[];
  language: string;
  selection?: AssistantSelectionInputDTO;
}
