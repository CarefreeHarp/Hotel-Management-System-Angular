import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable, concat, exhaustMap, take, takeWhile, timer } from 'rxjs';
import { BookingDraft } from '../models/booking';
import {
  RoomHoldRequestDTO,
  WompiBookingRequestDTO,
  WompiSubscriptionRequestDTO,
} from '../models/dto/request/wompi-payment-dto';
import {
  RoomHoldDTO,
  WompiCardConfigDTO,
  WompiCheckoutDTO,
  WompiPaymentResultDTO,
  WompiPaymentStatus,
} from '../models/dto/response/wompi-payment-dto';

interface WompiTokenizationWidget {
  open(onComplete: (result: unknown) => void): void;
}

const PAYMENT_CHECK_INTERVAL_MS = 3_000;
const MAX_PAYMENT_STATUS_CHECKS = 20;
const PAYMENT_IN_PROGRESS = new Set<WompiPaymentStatus>([
  'OPEN',
  'QUEUED',
  'PENDING',
  'REFUND_REQUIRED',
  'REFUND_SUBMITTED',
]);

type WompiWidgetConstructor = new (options: {
  publicKey: string;
  widgetOperation: 'tokenize';
}) => WompiTokenizationWidget;

declare global {
  interface Window {
    WidgetCheckout?: WompiWidgetConstructor;
  }
}

@Injectable({ providedIn: 'root' })
export class WompiService {
  private readonly http = inject(HttpClient);
  private readonly api = 'http://localhost:8080';
  private widgetLoader: Promise<WompiWidgetConstructor> | undefined;
  private widget: WompiTokenizationWidget | undefined;

  holdRoom(
    clientId: number,
    draft: BookingDraft,
  ): Observable<RoomHoldDTO> {
    return this.http.post<RoomHoldDTO>(
      `${this.api}/reservations/room-holds`,
      this.stay(clientId, draft),
    );
  }

  startBooking(
    clientId: number,
    draft: BookingDraft,
    amount: number,
  ): Observable<WompiCheckoutDTO> {
    const body: WompiBookingRequestDTO = {
      stay: this.stay(clientId, draft),
      services: draft.serviceIds.map(serviceId => ({ serviceId })),
      amount,
    };
    return this.http.post<WompiCheckoutDTO>(
      `${this.api}/wompi/booking`,
      body,
    );
  }

  startBalance(
    reservationId: number,
    clientId: number,
    amount: number,
  ): Observable<WompiCheckoutDTO> {
    return this.http.post<WompiCheckoutDTO>(
      `${this.api}/wompi/reservations/${reservationId}`,
      { amount },
      { params: { clientId } },
    );
  }

  cardConfiguration(clientId: number): Observable<WompiCardConfigDTO> {
    return this.http.get<WompiCardConfigDTO>(
      `${this.api}/wompi/card-config`,
      { params: { clientId } },
    );
  }

  // El widget aloja los campos en un iframe de Wompi. Su callback entrega el token, sin datos de tarjeta.
  async openCardAuthorization(
    publicKey: string,
    canOpen: () => boolean,
    onAuthorized: (cardToken: string) => void,
    onInvalid: () => void,
  ): Promise<void> {
    const WidgetCheckout = await this.loadWidget();
    if (!canOpen()) {
      return;
    }
    this.widget ??= new WidgetCheckout({
      publicKey,
      widgetOperation: 'tokenize',
    });
    let completed = false;
    this.widget.open(result => {
      if (completed || !canOpen()) {
        return;
      }
      completed = true;
      const paymentSource = this.cardSourceToken(result);
      if (paymentSource === undefined) {
        onInvalid();
        return;
      }
      onAuthorized(paymentSource);
    });
  }

  // El servidor registra la fuente de Wompi y cobra el ciclo correspondiente.
  startSubscription(
    clientId: number,
    cardToken: string,
    config: WompiCardConfigDTO,
    settlement: boolean,
  ): Observable<WompiPaymentResultDTO> {
    const endpoint = settlement ? 'subscriptions/settlement' : 'subscriptions';
    const body: WompiSubscriptionRequestDTO = {
      cardToken,
      acceptanceToken: config.acceptanceToken,
      personalDataToken: config.personalDataToken,
      recurringAuthorized: true,
    };
    return this.http.post<WompiPaymentResultDTO>(
      `${this.api}/wompi/${endpoint}`,
      body,
      { params: { clientId } },
    );
  }

  /** Consulta el retorno del checkout y emite el resultado final si llega durante el seguimiento. */
  watchResult(
    clientId: number,
    reference: string,
    transactionId: string | null,
  ): Observable<WompiPaymentResultDTO> {
    // El ID de la URL solo identifica la transacción. El backend verifica su referencia y su propietario.
    const initialResult = transactionId
      ? this.verifyResult(
        clientId,
        reference,
        transactionId,
      )
      : this.readResult(
        clientId,
        reference,
      );

    // A partir de la verificación inicial solo se lee el estado guardado. Se omite un turno si la lectura sigue en curso.
    const statusUpdates = timer(
      PAYMENT_CHECK_INTERVAL_MS,
      PAYMENT_CHECK_INTERVAL_MS,
    ).pipe(
      take(MAX_PAYMENT_STATUS_CHECKS),
      exhaustMap(() => this.readResult(
        clientId,
        reference,
      )),
    );
    return concat(
      initialResult,
      statusUpdates,
    ).pipe(
      takeWhile(
        (result) => PAYMENT_IN_PROGRESS.has(result.status),
        true,
      ),
    );
  }

  private readResult(
    clientId: number,
    reference: string,
  ): Observable<WompiPaymentResultDTO> {
    return this.http.get<WompiPaymentResultDTO>(
      `${this.api}/wompi/payments/${encodeURIComponent(reference)}`,
      { params: { clientId } },
    );
  }

  private verifyResult(
    clientId: number,
    reference: string,
    transactionId: string,
  ): Observable<WompiPaymentResultDTO> {
    return this.http.post<WompiPaymentResultDTO>(
      `${this.api}/wompi/payments/${encodeURIComponent(reference)}/verify`,
      { transactionId },
      { params: { clientId } },
    );
  }

  private stay(
    clientId: number,
    draft: BookingDraft,
  ): RoomHoldRequestDTO {
    return {
      checkInDate: draft.checkIn,
      checkOutDate: draft.checkOut,
      guestCount: draft.guests,
      room: {
        roomType: { roomTypeId: draft.roomTypeId },
        ...(draft.roomId === undefined ? {} : { roomId: draft.roomId }),
        ...(draft.automaticAssignment ? { automaticAssignment: true } : {}),
      },
      client: { clientId },
    };
  }

  private loadWidget(): Promise<WompiWidgetConstructor> {
    if (window.WidgetCheckout) {
      return Promise.resolve(window.WidgetCheckout);
    }
    if (this.widgetLoader) {
      return this.widgetLoader;
    }
    // Se descarga una vez y solo si el cliente abre la autorización. Un fallo permite volver a intentarlo.
    this.widgetLoader = new Promise<WompiWidgetConstructor>((resolve, reject) => {
      const script = document.createElement('script');
      script.src = 'https://checkout.wompi.co/widget.js';
      script.async = true;
      const fail = () => {
        script.remove();
        reject(new Error('Wompi widget did not load.'));
      };
      script.onload = () => {
        const WidgetCheckout = window.WidgetCheckout;
        if (WidgetCheckout) {
          resolve(WidgetCheckout);
        } else {
          fail();
        }
      };
      script.onerror = fail;
      document.head.appendChild(script);
    }).catch((error: unknown) => {
      this.widgetLoader = undefined;
      throw error;
    });
    return this.widgetLoader;
  }

  private cardSourceToken(result: unknown): string | undefined {
    if (typeof result !== 'object' || result === null || !('payment_source' in result)) {
      return undefined;
    }
    const source = result.payment_source;
    if (typeof source !== 'object' || source === null || !('token' in source) || !('type' in source)) {
      return undefined;
    }
    return typeof source.type === 'string' && source.type.toUpperCase() === 'CARD'
      && typeof source.token === 'string' && /^tok_(test|prod)_/.test(source.token)
      ? source.token
      : undefined;
  }
}
