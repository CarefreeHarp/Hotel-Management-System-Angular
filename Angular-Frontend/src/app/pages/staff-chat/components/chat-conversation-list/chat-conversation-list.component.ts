import { DatePipe } from '@angular/common';
import { Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { StaffAvatarComponent } from '../../../../components/staff-avatar/staff-avatar.component';
import { ChatConversationDTO } from '../../../../models/dto/response/chat-dto';

/**
 * Operarios a cargo del administrador, con el último mensaje y los pendientes. La página la
 * actualiza cada 2 s; elegir uno abre su conversación sin recargar la lista.
 */
@Component({
  selector: 'app-chat-conversation-list',
  imports: [DatePipe, RouterLink, StaffAvatarComponent, TranslocoPipe],
  templateUrl: './chat-conversation-list.component.html',
  styleUrl: './chat-conversation-list.component.scss',
})
export class ChatConversationListComponent {
  @Input({ required: true }) conversations: ChatConversationDTO[] = [];
  @Input() selectedId: number | undefined;
  // Área de la página (/admin) para armar el enlace de cada conversación.
  @Input({ required: true }) base = '';

  // Hora para los mensajes de hoy y fecha para los anteriores, como en las aplicaciones de mensajería.
  dateFormat(sentAt: string): string {
    const today = new Date();
    const sent = new Date(sentAt);
    return sent.toDateString() === today.toDateString() ? 'shortTime' : 'shortDate';
  }
}
