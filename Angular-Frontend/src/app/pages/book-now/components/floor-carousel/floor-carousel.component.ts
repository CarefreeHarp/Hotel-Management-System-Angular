import { Component, Input, Output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Subject } from 'rxjs';

const DRAG_START_THRESHOLD = 8;

export interface FloorOption {
  level: number;
  available: number;
}

@Component({
  selector: 'app-floor-carousel',
  imports: [TranslocoPipe],
  templateUrl: './floor-carousel.component.html',
  styleUrl: './floor-carousel.component.scss',
})
export class FloorCarouselComponent {
  @Input({ required: true }) options: FloorOption[] = [];
  @Input({ required: true }) activeLevel = 0;

  private readonly selection = new Subject<number>();
  @Output() readonly floorChange = this.selection.asObservable();
  private dragStart: PointerEvent | undefined;
  private dragCenter: number | undefined;
  private pixelsPerFloor = 0;

  get isDragging(): boolean {
    return this.dragCenter !== undefined;
  }

  private get activeIndex(): number {
    return this.options.findIndex(option => option.level === this.activeLevel);
  }

  // Las tarjetas siguen el orden de los pisos y dejan libre el lado que llega al extremo.
  get cards() {
    const selectedIndex = this.activeIndex;
    const visualCenter = this.dragCenter ?? selectedIndex;
    return this.options.map((option, index) => {
      const offset = index - visualCenter;
      const selectedOffset = index - selectedIndex;
      return {
        ...option,
        offset,
        distance: Math.abs(offset),
        selected: selectedOffset === 0,
        outsideSelection: Math.abs(selectedOffset) > 2,
      };
    });
  }

  select(level: number): void {
    if (level !== this.activeLevel) {
      this.selection.next(level);
    }
  }

  private move(step: number): void {
    const current = this.activeIndex;
    if (current < 0) return;

    // Una posición fuera de la lista deja el carrusel en el extremo.
    const option = this.options[current + step];
    if (option) this.select(option.level);
  }

  handleKey(event: KeyboardEvent): void {
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
    event.preventDefault();
    const step = event.key === 'ArrowRight' ? 1 : -1;
    this.move(step * this.readingDirection(event));
    // El contenedor conserva el foco del teclado aunque la tarjeta salga de la vista.
    if (event.target instanceof HTMLElement && event.target.closest('.card')) {
      const group = event.currentTarget;
      if (group instanceof HTMLElement) {
        group.focus();
      }
    }
  }

  startDrag(event: PointerEvent): void {
    if (this.dragStart || !event.isPrimary || event.button !== 0 || this.options.length < 2) return;
    this.dragStart = event;
  }

  updateDrag(event: PointerEvent): void {
    const start = this.dragStart;
    const carousel = event.currentTarget;
    if (!start || start.pointerId !== event.pointerId || !(carousel instanceof HTMLElement)) return;

    const horizontal = event.clientX - start.clientX;
    if (!this.isDragging) {
      const vertical = event.clientY - start.clientY;
      if (Math.abs(horizontal) < DRAG_START_THRESHOLD || Math.abs(horizontal) <= Math.abs(vertical)) return;

      // La distancia entre tarjetas se comparte con los estilos para seguir
      // al puntero también cuando el carrusel cambia de tamaño.
      const stepRatio = Number(
        getComputedStyle(carousel)
          .getPropertyValue('--floor-step-ratio')
      );
      this.pixelsPerFloor = carousel.clientWidth * stepRatio;
      if (this.pixelsPerFloor <= 0) return;

      // La captura permite soltar fuera del carrusel y evita un clic accidental.
      carousel.setPointerCapture(event.pointerId);
    }

    // El centro visual admite fracciones y se limita a los extremos.
    // Solo al soltar se confirma el piso y se actualiza el plano.
    const movement = horizontal / this.pixelsPerFloor * this.readingDirection(event);
    this.dragCenter = Math.min(
      this.options.length - 1,
      Math.max(
        0,
        this.activeIndex - movement
      )
    );
  }

  finishDrag(event: PointerEvent): void {
    if (this.dragStart?.pointerId !== event.pointerId) return;

    if (this.isDragging) {
      this.updateDrag(event);
    }
    const center = this.dragCenter;
    this.cancelDrag(event);

    if (center !== undefined) {
      const option = this.options[Math.round(center)];
      if (option) this.select(option.level);
    }
  }

  cancelDrag(event: PointerEvent): void {
    if (this.dragStart?.pointerId !== event.pointerId) return;
    this.dragStart = undefined;
    this.dragCenter = undefined;
  }

  private readingDirection(event: Event): number {
    const group = event.currentTarget;
    return group instanceof HTMLElement && group.matches(':dir(rtl)') ? -1 : 1;
  }
}
