import { AtlanBenefitComponent } from '../../../../components/atlan-benefit/atlan-benefit.component';
import { AsyncPipe, CurrencyPipe, DatePipe } from '@angular/common';
import { Component, ElementRef, Input, Output, ViewChild } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { BehaviorSubject, combineLatest, map, Subject } from 'rxjs';
import { OptimizedImageDirective } from '../../../../directives/optimized-image.directive';
import { BookingQuoteDTO } from '../../../../models/dto/response/booking-response-dto';
import { ServiceCatalogDTO } from '../../../../models/dto/response/service-catalog-dto';
import { fadeIn } from '../../../../utils/motion';
/** Mantiene la selección local y emite sus identificadores al paso padre, sin guardar la reserva. */
@Component({
  selector: 'app-booking-services',
  imports: [AtlanBenefitComponent, OptimizedImageDirective, CurrencyPipe, AsyncPipe, DatePipe, TranslocoPipe],
  templateUrl: './booking-services.component.html',
  styleUrl: './booking-services.component.scss',
})
export class BookingServicesComponent {
  @Input({ required: true }) quote: BookingQuoteDTO | undefined;
  // BehaviorSubject guarda el valor actual. next avisa a la vista cuando cambia.
  private readonly servicesSubject = new BehaviorSubject<ServiceCatalogDTO[]>(
    [],
  );
  private readonly idsSubject = new BehaviorSubject<number[]>([]);
  private readonly categorySubject = new BehaviorSubject('all');
  private readonly pageSubject = new BehaviorSubject(0);
  @Input({ required: true }) set services(value: ServiceCatalogDTO[]) {
    this
      .servicesSubject
      .next(value);
  }
  @Input({ required: true }) set initialIds(value: number[]) {
    this
      .idsSubject
      .next([...value]);
  }
  @ViewChild('cartTotal') private cartTotal?: ElementRef<HTMLElement>;
  protected readonly selectedSubject = new Subject<number[]>();
  @Output('selected') readonly selected$ = this
    .selectedSubject
    .asObservable();
  // combineLatest recalcula la vista con los últimos datos y filtros, sin repetir la consulta HTTP.
  readonly state$ = combineLatest([
    this.servicesSubject,
    this.idsSubject,
    this.categorySubject,
    this.pageSubject,
  ]).pipe(
    map(([services, ids, category, page]) => {
      const filtered = services.filter(
        (service) => category === 'all' || service.category === category,
      );
      // Reparte el catálogo filtrado entre dos páginas. ceil conserva el elemento impar y max evita un tamaño cero.
      const pageSize = Math.max(1, Math.ceil(filtered.length / 2));
      const cart = services.filter((service) =>
        ids.includes(service.serviceId),
      );
      const categories: string[] = [];
      for (const service of services) {
        if (!categories.includes(service.category)) {
          categories.push(service.category);
        }
      }
      let total = 0;
      for (const service of cart) {
        total += service.price;
      }
      return {
        ids,
        category,
        page,
        filtered,
        pageSize,
        cart,
        categories: ['all', ...categories],
        visible: filtered.slice(page * pageSize, (page + 1) * pageSize),
        total,
      };
    }),
  );
  filter(value: string): void {
    this
      .pageSubject
      .next(0);
    this
      .categorySubject
      .next(value);
  }
  changePage(value: number): void {
    this
      .pageSubject
      .next(value);
  }
  clear(): void {
    if (!this
      .idsSubject
      .value
      .length) {
      return;
    }
    this
      .idsSubject
      .next([]);
    this.highlightTotal();
  }
  add(id: number): void {
    const ids = this
      .idsSubject
      .value;
    if (!ids.includes(id)) {
      this
        .idsSubject
        .next([...ids, id]);
      this.highlightTotal();
    }
  }
  remove(id: number): void {
    const ids = this
      .idsSubject
      .value;
    if (ids.includes(id)) {
      this
        .idsSubject
        .next(ids.filter((value) => value !== id));
      this.highlightTotal();
    }
  }

  // El total cambia en el mismo elemento: el fundido llama la atención sobre el nuevo precio.
  private highlightTotal(): void {
    fadeIn(this.cartTotal?.nativeElement, 120);
  }
}
