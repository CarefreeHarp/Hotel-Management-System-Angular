import { CurrencyPipe } from '@angular/common';
import { AfterViewInit, Component, ElementRef, Input, OnDestroy, Output, ViewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { Subject } from 'rxjs';
import { ButtonComponent } from '../../../../components/button/button.component';
import { ATLAN_PLUS_PRICE } from '../../../../models/subscription';

/** Ofrece el plan sin interrumpir el borrador. El padre comprueba una sola vez si el cliente tiene suscripción. */
@Component({
  selector: 'app-atlan-plus-offer-dialog',
  imports: [ButtonComponent, RouterLink, CurrencyPipe, TranslocoPipe],
  templateUrl: './atlan-plus-offer-dialog.component.html',
  styleUrl: './atlan-plus-offer-dialog.component.scss',
})
export class AtlanPlusOfferDialogComponent implements AfterViewInit, OnDestroy {
  @Input({ required: true }) clientId = 0;
  @ViewChild('dialog') private dialog?: ElementRef<HTMLDialogElement>;
  private readonly dismissedSubject = new Subject<void>();
  @Output() readonly dismissed = this
    .dismissedSubject
    .asObservable();
  readonly price = ATLAN_PLUS_PRICE;

  ngAfterViewInit(): void {
    // El diálogo nativo restringe el foco a la oferta y permite cerrarla con Escape, igual que la confirmación de cancelación.
    this
      .dialog
      ?.nativeElement
      .showModal();
  }

  dismiss(event?: Event): void {
    event?.preventDefault();
    this
      .dialog
      ?.nativeElement
      .close();
    this
      .dismissedSubject
      .next();
  }

  ngOnDestroy(): void {
    // Al navegar o continuar la reserva, se libera la capa modal y el navegador puede restituir el foco.
    this
      .dialog
      ?.nativeElement
      .close();
    this
      .dismissedSubject
      .complete();
  }
}
