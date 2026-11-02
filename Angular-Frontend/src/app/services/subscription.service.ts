import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map } from 'rxjs';
import { CardPayment } from '../models/booking';
import { SubscriptionDetail, SubscriptionReceipt } from '../models/subscription';

/** La identidad solo viaja en la URL. Los datos de tarjeta se envían en el cuerpo y nunca se guardan. */
@Injectable({ providedIn: 'root' })
export class SubscriptionService {
  private readonly http = inject(HttpClient);
  private readonly api = 'http://localhost:8080/subscriptions';

  read(clientId: number) {
    return this.http.get<SubscriptionDetail | null>(this.api, { params: { clientId } })
      .pipe(map((value) => value ?? undefined));
  }

  subscribe(clientId: number, payment: CardPayment) {
    return this.http.post<SubscriptionDetail>(this.api, payment, { params: { clientId } });
  }

  pay(clientId: number, payment: CardPayment) {
    return this.http.post<SubscriptionDetail>(`${this.api}/payments`, payment, { params: { clientId } });
  }

  cancel(clientId: number) {
    return this.http.delete<void>(this.api, { params: { clientId } });
  }

  history(clientId: number) {
    return this.http.get<SubscriptionReceipt[]>(`${this.api}/history`, { params: { clientId } });
  }
}
