import { Component, ElementRef, Input, ViewChild } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { OptimizedImageDirective } from '../../../../directives/optimized-image.directive';
@Component({
  selector: 'app-service-gallery',
  imports: [OptimizedImageDirective, TranslocoPipe],
  templateUrl: './service-gallery.component.html',
  styleUrl: './service-gallery.component.scss',
})
export class ServiceGalleryComponent {
  @Input({ required: true }) name = '';
  @Input({ required: true }) mainPhoto = '';
  @Input() photos: string[] = [];
  @ViewChild('lightbox') lightbox?: ElementRef<HTMLDialogElement>;
  selectedIndex = 0;
  get images(): string[] {
    return [this.mainPhoto, ...this.photos].filter(Boolean);
  }
  open(index: number): void {
    this.selectedIndex = index;
    this
      .lightbox
      ?.nativeElement
      .showModal();
  }
  // La navegación vuelve al principio o al final al llegar a los extremos de la galería.
  movePhoto(direction: number): void {
    const count = this.images.length;
    if (count < 2) return;
    this.selectedIndex = (this.selectedIndex + direction + count) % count;
  }

  onKeydown(event: KeyboardEvent): void {
    if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
      event.preventDefault();
      this.movePhoto(event.key === 'ArrowLeft' ? -1 : 1);
    }
  }
  close(): void {
    this
      .lightbox
      ?.nativeElement
      .close();
  }
  backdrop(event: MouseEvent): void {
    if (event.target === this
      .lightbox
      ?.nativeElement) {
      this.close();
    }
  }
}
