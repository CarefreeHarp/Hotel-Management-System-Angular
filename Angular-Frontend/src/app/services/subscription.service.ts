import { CardPaymentRequestDTO } from '../models/dto/request/card-payment-request-dto';
import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map } from 'rxjs';
import { SubscriptionDetailDTO, SubscriptionReceiptDTO } from '../models/dto/response/subscription-response-dto';

/** La identidad solo viaja en la URL. Los datos de tarjeta se envían en el cuerpo y nunca se guardan. */
@Injectable({ providedIn: 'root' })
export class SubscriptionService {
  private readonly http = inject(HttpClient);
  private readonly api = 'http://localhost:8080/subscriptions';

  read(clientId: number) {
    return this
      .http
      .get<SubscriptionDetailDTO | null>(
      this.api,
      { params: { clientId } }
    )
      .pipe(map((value) => value ?? undefined));
  }

  subscribe(
    clientId: number,
    payment: CardPaymentRequestDTO
  ) {
    return this
      .http
      .post<SubscriptionDetailDTO>(
      this.api,
      payment,
      { params: { clientId } }
    );
  }

  pay(
    clientId: number,
    payment: CardPaymentRequestDTO
  ) {
    return this
      .http
      .post<SubscriptionDetailDTO>(
      `${this.api}/payments`,
      payment,
      { params: { clientId } }
    );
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
