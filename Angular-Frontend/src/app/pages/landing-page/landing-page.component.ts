import {
  AfterViewInit,
  Component,
  ElementRef,
  OnDestroy,
  inject,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoPipe } from '@jsverse/transloco';
import { fromEvent, merge, startWith } from 'rxjs';
import { FooterComponent } from '../../components/footer/footer.component';
import { HeaderComponent } from '../../components/header/header.component';
import { HeroComponent } from './components/hero/hero.component';
import { HotelVideoComponent } from './components/hotel-video/hotel-video.component';
import { LandingServicesComponent } from './components/landing-services/landing-services.component';
import { SuitesComponent } from './components/suites/suites.component';

const HERO_FADE_VIEWPORT_FRACTION = 0.45;

@Component({
  selector: 'app-landing-page',
  imports: [
    HeaderComponent,
    FooterComponent,
    HeroComponent,
    HotelVideoComponent,
    SuitesComponent,
    LandingServicesComponent,
    TranslocoPipe,
  ],
  templateUrl: './landing-page.component.html',
  styleUrl: './landing-page.component.scss',
})
export class LandingPageComponent implements AfterViewInit, OnDestroy {

  scrollProgress: number = 0;
  heroScrollProgress = 0;
  isHeaderHidden: boolean = false;

  private elementRef = inject<ElementRef<HTMLElement>>(ElementRef);
  private fadeObserver?: IntersectionObserver;

  constructor() {
    merge(
      fromEvent(
        window,
        'scroll',
      ),
      fromEvent(
        window,
        'resize',
      ),
    )
      .pipe(
        startWith(undefined),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.updateScrollProgress());
  }

  // Los elementos con la clase fade-in aparecen una sola vez al entrar en pantalla.
  ngAfterViewInit(): void {
    // IntersectionObserver avisa al alcanzar el umbral visible, sin medir cada elemento en cada evento de scroll.
    const fadeObserver = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry
              .target
              .classList
              .add('is-visible');
            fadeObserver.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.15, rootMargin: '0px 0px -60px 0px' },
    );

    this
      .elementRef
      .nativeElement
      .querySelectorAll('.fade-in')
      .forEach((element) => fadeObserver.observe(element));
    this.fadeObserver = fadeObserver;
  }

  ngOnDestroy(): void {
    // El observador nativo no pertenece al ciclo de suscripciones de RxJS y se desconecta explícitamente.
    this
      .fadeObserver
      ?.disconnect();
  }
  updateScrollProgress(): void {
    const viewportHeight = window.innerHeight;
    const scrollOffset = Math.max(0, window.scrollY);
    const maxScroll =
      document
        .documentElement
        .scrollHeight - viewportHeight;
    this.scrollProgress =
      maxScroll > 0 ? (scrollOffset / maxScroll) * 100 : 0;

    // El título termina de desvanecerse dentro de la portada, con un tramo proporcional a la ventana.
    this.heroScrollProgress = Math.min(
      scrollOffset / (viewportHeight * HERO_FADE_VIEWPORT_FRACTION),
      1,
    );
  }
}
