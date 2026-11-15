import {
  AfterViewInit,
  Component,
  ElementRef,
  Input,
  LOCALE_ID,
  NgZone,
  OnChanges,
  OnDestroy,
  ViewChild,
  inject,
} from '@angular/core';
import type { EChartsOption } from 'echarts';
import { BarChart, LineChart, PieChart } from 'echarts/charts';
import {
  AriaComponent,
  DataZoomComponent,
  GraphicComponent,
  GridComponent,
  LegendComponent,
  ToolboxComponent,
  TooltipComponent,
} from 'echarts/components';
import type { EChartsType } from 'echarts/core';
import { init, registerLocale, use } from 'echarts/core';
import langAR from 'echarts/i18n/langAR-obj.js';
import langES from 'echarts/i18n/langES-obj.js';
import langFR from 'echarts/i18n/langFR-obj.js';
import langPTbr from 'echarts/i18n/langPT-br-obj.js';
import langRU from 'echarts/i18n/langRU-obj.js';
import { SVGRenderer } from 'echarts/renderers';

// Solo se registran los gráficos y controles de esta página. La ruta carga este módulo bajo demanda.
use([
  BarChart,
  LineChart,
  PieChart,
  AriaComponent,
  DataZoomComponent,
  GridComponent,
  GraphicComponent,
  LegendComponent,
  ToolboxComponent,
  TooltipComponent,
  SVGRenderer,
]);
// ECharts incluye inglés y chino (EN, ZH). Las demás traducciones de sus textos propios
// (descripción accesible, meses) se registran con el código en mayúsculas que se pasa a init.
// ECharts no trae hebreo: con un código sin registrar (HE) usa sus textos en inglés.
registerLocale('ES', langES);
registerLocale('FR', langFR);
registerLocale('PT', langPTbr);
registerLocale('RU', langRU);
registerLocale('AR', langAR);

/** Gestiona el lienzo y su ciclo de vida. Las opciones y datos pertenecen a la página. */
@Component({
  selector: 'app-analytics-chart',
  templateUrl: './analytics-chart.component.html',
  styleUrl: './analytics-chart.component.scss',
})
export class AnalyticsChartComponent
  implements AfterViewInit, OnChanges, OnDestroy {
  @Input({ required: true }) options: EChartsOption | undefined;
  @Input({ required: true }) label = '';
  @ViewChild('container') private container?: ElementRef<HTMLDivElement>;
  private readonly zone = inject(NgZone);
  // es-CO → ES, en-US → EN, zh-Hans → ZH, ar → AR.
  private readonly chartLocale = inject(LOCALE_ID)
    .slice(0, 2)
    .toUpperCase();
  private chart: EChartsType | undefined;
  private observer: ResizeObserver | undefined;

  /** Captura la gráfica visible y la convierte a PNG para incluirla en el informe PDF. */
  capture(): Promise<string> {
    if (!this.chart || !this.container) {
      return Promise.reject(new Error('Chart is not ready'));
    }
    // ECharts usa SVG en esta pantalla. El navegador lo rasteriza para que PDFBox pueda insertarlo.
    const source = this.chart.getDataURL({
      type: 'svg',
      excludeComponents: ['toolbox'],
    });
    const width = this.container.nativeElement.clientWidth;
    const height = this.container.nativeElement.clientHeight;
    return new Promise((resolve, reject) => {
      const image = new Image();
      image.onload = () => {
        try {
          const canvas = document.createElement('canvas');
          const scale = Math.min(2, 2048 / width, 2048 / height);
          canvas.width = Math.round(width * scale);
          canvas.height = Math.round(height * scale);
          const context = canvas.getContext('2d');
          if (!context || !width || !height) {
            reject(new Error('Chart image is unavailable'));
            return;
          }
          context.fillStyle = '#ffffff';
          context.fillRect(0, 0, canvas.width, canvas.height);
          context.drawImage(image, 0, 0, canvas.width, canvas.height);
          resolve(canvas.toDataURL('image/png'));
        } catch (error) {
          reject(error);
        }
      };
      image.onerror = () => reject(new Error('Chart image could not be loaded'));
      image.src = source;
    });
  }

  ngAfterViewInit(): void {
    const element = this
      .container
      ?.nativeElement;
    if (!element) {
      return;
    }
    // El movimiento del puntero no necesita disparar detección de cambios en Angular.
    this
      .zone
      .runOutsideAngular(() => {
      this.chart = init(element, undefined, { renderer: 'svg', locale: this.chartLocale });
      this.render();
      // ResizeObserver detecta cambios del contenedor, no solo de la ventana, y adapta el gráfico a su nuevo espacio.
      this.observer = new ResizeObserver(() => this
        .chart
        ?.resize());
      this
        .observer
        .observe(element);
    });
  }

  ngOnChanges(): void {
    this
      .zone
      .runOutsideAngular(() => this.render());
  }

  private render(): void {
    if (this.options) {
      this
        .chart
        ?.setOption(
        {
          ...this.options,
          animation: !window
            .matchMedia('(prefers-reduced-motion: reduce)')
            .matches,
        },
        // Reemplaza las opciones previas para no conservar series o etiquetas de filtros anteriores.
        { notMerge: true },
      );
    }
  }

  ngOnDestroy(): void {
    // El observador y ECharts son recursos externos a Angular. Hay que desconectarlos al abandonar la página.
    this
      .observer
      ?.disconnect();
    this
      .chart
      ?.dispose();
  }
}
