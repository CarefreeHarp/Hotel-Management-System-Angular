// Lado de la conversación que escribió el mensaje. Solo decide la posición de la burbuja; no se muestra como texto.
export type ChatSender = 'ADMIN' | 'OPERATOR';

// Mensaje del chat del personal, como ChatMessageDTO en el backend. La foto se descarga aparte.
export interface ChatMessageDTO {
  messageId: number;
  sender: ChatSender;
  senderName: string;
  // Lo escribió la cuenta actual. Un administrador nuevo ve los de su antecesor del lado ADMIN, pero no propios.
  mine: boolean;
  body?: string;
  photo: boolean;
  photoWidth?: number;
  photoHeight?: number;
  sentAt: string;
  // Corazón de quien recibió el mensaje.
  hearted: boolean;
}

// Respuesta de GET /chats/{operatorId}/messages: la última página al abrir, o solo lo nuevo en cada consulta.
export interface ChatThreadDTO {
  operatorId: number;
  operatorName: string;
  adminName: string;
  messages: ChatMessageDTO[];
  // Solo al abrir o al pedir anteriores: hay mensajes más antiguos que la página.
  hasOlder?: boolean;
  // Último mensaje propio que el otro lado ya vio. Los anteriores también están vistos.
  seenUpTo?: number;
  // Mensajes con corazón desde since. Los demás que están en pantalla no lo tienen.
  heartedIds?: number[];
}

// Fila de la lista de chats. name es la otra persona; last* faltan si aún no hay mensajes.
export interface ChatConversationDTO {
  operatorId: number;
  name: string;
  lastBody?: string;
  lastPhoto?: boolean;
  lastSender?: ChatSender;
  lastMine?: boolean;
  lastSentAt?: string;
  unread: number;
}
