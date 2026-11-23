import { Component, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { EMPTY, catchError, exhaustMap, map } from 'rxjs';
import { AdminHeaderComponent } from '../../components/admin-header/admin-header.component';
import { PageHeadingComponent } from '../../components/page-heading/page-heading.component';
import { ChatConversationDTO, ChatSender } from '../../models/dto/response/chat-dto';
import { ChatService } from '../../services/chat.service';
import { SessionService } from '../../services/session.service';
import { basePath } from '../../utils/base-path';
import { showErrorPage } from '../../utils/error-page';
import { ChatConversationListComponent } from './components/chat-conversation-list/chat-conversation-list.component';
import { ChatThreadComponent } from './components/chat-thread/chat-thread.component';

/**
 * Chat del personal. El administrador ve a sus operarios a la izquierda y la conversación elegida a la
 * derecha; en el teléfono, primero la lista y luego la conversación. El operario ve solo la suya.
 */
@Component({
  selector: 'app-staff-chat',
  imports: [AdminHeaderComponent, ChatConversationListComponent, ChatThreadComponent, PageHeadingComponent, TranslocoPipe],
  templateUrl: './staff-chat.component.html',
  styleUrl: './staff-chat.component.scss',
})
export class StaffChatComponent {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly chat = inject(ChatService);
  private readonly session = inject(SessionService);
  readonly base = basePath(this.route);
  readonly side: ChatSender = this.base === '/operator' ? 'OPERATOR' : 'ADMIN';
  conversations: ChatConversationDTO[] | undefined;
  listFailed = false;
  selectedId: number | undefined;

  constructor() {
    if (this.side === 'OPERATOR') {
      // La conversación del operario es la suya: el id sale de la sesión, nunca de la URL.
      this.selectedId = this
        .session
        .profile()
        ?.operatorId;
      return;
    }

    this
      .route
      .paramMap
      .pipe(
      map((params) => params.get('operatorId')),
      takeUntilDestroyed(),
    )
      .subscribe((value) => {
        if (value === null) {
          this.selectedId = undefined;
          return;
        }
        const id = Number(value);
        if (!Number.isSafeInteger(id) || id <= 0) {
          showErrorPage(this.router, this.route, 400);
          return;
        }
        this.selectedId = id;
      });

    // La lista también se consulta cada 2 s: los pendientes y el orden cambian cuando escribe otro operario.
    this
      .chat
      .ticks
      .pipe(
      exhaustMap(() => this
        .chat
        .conversations()
        .pipe(catchError(() => {
        // Un fallo temporal conserva la última lista; solo se avisa si nunca se pudo cargar.
        this.listFailed = this.conversations === undefined;
        return EMPTY;
      }))),
      takeUntilDestroyed(),
    )
      .subscribe((conversations) => {
        this.conversations = conversations;
        this.listFailed = false;
      });
  }
}
