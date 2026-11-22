import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map } from 'rxjs';
import { SubscriptionDetailDTO, SubscriptionReceiptDTO } from '../models/dto/response/subscription-response-dto';

/** Consulta y cancela planes. El JWT autentica al cliente y el backend comprueba la pertenencia. */
@Injectable({ providedIn: 'root' })
export class SubscriptionService {
  private readonly http = inject(HttpClient);
  private readonly api = `${BACKEND_ORIGIN}/subscriptions`;

  read(clientId: number) {
    return this
      .http
      .get<SubscriptionDetailDTO | null>(
      this.api,
      { params: { clientId } }
    )
      .pipe(map((value) => value ?? undefined));
  }

  cancel(clientId: number) {
    return this
      .http
      .delete<void>(this.api, { params: { clientId } });
  }

  history(clientId: number) {
    return this
      .http
      .get<SubscriptionReceiptDTO[]>(
      `${this.api}/history`,
      { params: { clientId } }
    );
  }
}
