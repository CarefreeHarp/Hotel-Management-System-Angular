import { BACKEND_ORIGIN } from '../config/backend-origin';
import { HttpClient } from '@angular/common/http';
import { inject, Injectable, NgZone } from '@angular/core';
import { Router } from '@angular/router';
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

interface WompiWidget {
  open(onComplete: (result: unknown) => void): void;
}

interface WompiPaymentWidgetOptions {
  publicKey: string;
  currency: 'COP';
  amountInCents: number;
  reference: string;
  signature: { integrity: string };
  expirationTime: string;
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

type WompiWidgetConstructor = new (options: WompiPaymentWidgetOptions | {
  publicKey: string;
  widgetOperation: 'tokenize';
}) => WompiWidget;

const LOOPBACK_HOSTS = new Set(['localhost', '127.0.0.1', '[::1]']);

declare global {
  interface Window {
    WidgetCheckout?: WompiWidgetConstructor;
  }
}

@Injectable({ providedIn: 'root' })
export class WompiService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly zone = inject(NgZone);
  private readonly api = BACKEND_ORIGIN;
  private widgetLoader: Promise<WompiWidgetConstructor> | undefined;
  private widget: WompiWidget | undefined;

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

  /** Abre el pago firmado. En Sandbox local el widget devuelve el ID sin pedir a Wompi una redirección a localhost. */
  async openCheckout(
    checkout: WompiCheckoutDTO,
    isCurrent: () => boolean,
  ): Promise<void> {
    if (!isCurrent()) {
      return;
    }

    const url = new URL(checkout.url);
    const params = url.searchParams;
    const publicKey = params.get('public-key');
    const redirectUrl = params.get('redirect-url');
    const isLocalSandbox = publicKey?.startsWith('pub_test_')
      && redirectUrl !== null
      && LOOPBACK_HOSTS.has(window.location.hostname)
      && LOOPBACK_HOSTS.has(new URL(redirectUrl).hostname);
    if (!isLocalSandbox) {
      window.location.assign(checkout.url);
      return;
    }

    const reference = params.get('reference');
    const currency = params.get('currency');
    const amountInCents = Number(params.get('amount-in-cents'));
    const integrity = params.get('signature:integrity');
    const expirationTime = params.get('expiration-time');
    if (!publicKey || !reference || currency !== 'COP' || !integrity || !expirationTime
        || !Number.isSafeInteger(amountInCents) || amountInCents <= 0) {
      throw new Error('Invalid Wompi checkout parameters.');
    }

    const WidgetCheckout = await this.loadWidget();
    if (!isCurrent()) {
      return;
    }

    // Se conservan el monto, la referencia y el vencimiento exactos de la firma del servidor.
    const widget = new WidgetCheckout({
      publicKey,
      reference,
      currency,
      amountInCents,
      signature: { integrity },
      expirationTime,
    });
    let completed = false;
    widget.open((result) => {
      if (completed || !isCurrent()) {
        return;
      }
      const transactionId = this.checkoutTransactionId(result);
      if (!transactionId) {
        return;
      }
      completed = true;
      // El perfil pide al backend verificar el ID. El estado que entrega el widget no autoriza la reserva.
      this.zone.run(() => {
        void this.router.navigate(
          ['/profile'],
          { queryParams: { reference, id: transactionId } },
        );
      });
    });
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

  private checkoutTransactionId(result: unknown): string | undefined {
    if (result === null || typeof result !== 'object' || !('transaction' in result)) {
      return undefined;
    }
    const transaction = result.transaction;
    if (transaction === null || typeof transaction !== 'object' || !('id' in transaction)) {
      return undefined;
    }
    return typeof transaction.id === 'string' ? transaction.id : undefined;
  }
}
