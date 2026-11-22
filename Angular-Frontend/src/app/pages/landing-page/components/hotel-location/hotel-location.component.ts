import { DOCUMENT } from '@angular/common';
import {
  AfterViewInit,
  Component,
  ElementRef,
  inject,
  NgZone,
  OnDestroy,
  ViewChild,
  ViewEncapsulation,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
// Solo tipos: el código de MapLibre llega con import() cuando la sección se acerca a la pantalla.
import type {
  ControlPosition,
  ExpressionSpecification,
  GeoJSONSource,
  Map as MapLibreMap,
  Popup,
  StyleSpecification,
} from 'maplibre-gl';
import { GuestCountryService } from '../../../../services/guest-country.service';
import { countryName, sortByCountryName } from '../../../../utils/countries';
import { prefersReducedMotion } from '../../../../utils/motion';
import { COUNTRY_CENTERS } from './country-centers';
import {
  basePaint,
  COUNTRY_ZOOM,
  countryFeatures,
  GUEST_LAYERS,
  GUEST_SOURCE,
  GuestCountry,
  HOTEL_POSITION,
  HOTEL_ZOOM,
  loadMapStylesheet,
  mapLocale,
  MapPalette,
  pointPaint,
  prepareStyle,
  readPalette,
  STYLE_URL,
  WORLD_BOUNDS,
} from './hotel-map';

type MapLibre = typeof import('maplibre-gl');
type PaintProperty = Parameters<MapLibreMap['setPaintProperty']>[1];
export type LocationView = 'hotel' | 'guests';
// waiting: la sección aún está lejos y MapLibre no se ha descargado.
type MapStatus = 'waiting' | 'loading' | 'ready' | 'error';
type CountriesState =
  | { status: 'loading' }
  | { status: 'ready'; countries: GuestCountry[] }
  | { status: 'error' };

/**
 * «Dónde encontrarnos»: un mapa con dos vistas. «Ver el hotel» centra la ubicación ficticia de Atlan Suites
 * en Singapur; «Ubicación de nuestros clientes» muestra el mundo con un punto por país representado.
 * La lista de países es HTML normal: sigue disponible, con teclado y lector de pantalla, aunque el mapa falle.
 */
@Component({
  selector: 'app-hotel-location',
  imports: [TranslocoPipe],
  templateUrl: './hotel-location.component.html',
  styleUrl: './hotel-location.component.scss',
  // MapLibre crea controles, marcador y ventanas fuera de la plantilla, donde el encapsulado de Angular no llega.
  // Por eso los estilos van anidados bajo app-hotel-location en lugar de encapsularse.
  encapsulation: ViewEncapsulation.None,
})
export class HotelLocationComponent implements AfterViewInit, OnDestroy {
  @ViewChild('mapContainer', { static: true }) private mapContainer!: ElementRef<HTMLElement>;
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly zone = inject(NgZone);
  private readonly document = inject(DOCUMENT);
  private readonly transloco = inject(TranslocoService);
  private readonly language = this.transloco.getActiveLang();

  view: LocationView = 'hotel';
  mapStatus: MapStatus = 'waiting';
  countries: CountriesState = { status: 'loading' };
  selected: string | undefined;
  // Enlace externo para llegar aunque el mapa interactivo no cargue.
  readonly osmUrl = `https://www.openstreetmap.org/?mlat=${HOTEL_POSITION[1]}&mlon=${HOTEL_POSITION[0]}#map=17/${HOTEL_POSITION[1]}/${HOTEL_POSITION[0]}`;

  private maplibre: MapLibre | undefined;
  private map: MapLibreMap | undefined;
  private popup: Popup | undefined;
  private nearObserver: IntersectionObserver | undefined;
  private themeObserver: MutationObserver | undefined;
  private destroyed = false;

  constructor() {
    // Solo llegan códigos ISO. El nombre sale de Intl en el idioma activo y el punto, del catálogo local.
    inject(GuestCountryService)
      .publicCountries()
      .pipe(takeUntilDestroyed())
      .subscribe({
        next: (response) => {
          this.countries = { status: 'ready', countries: this.describe(response.countries) };
          this.updateCountrySource();
        },
        // Un fallo deja intactos el mapa y el resto de la landing; solo se avisa en la lista.
        error: () => (this.countries = { status: 'error' }),
      });
  }

  ngAfterViewInit(): void {
    if (typeof IntersectionObserver === 'undefined') {
      void this.loadMap();
      return;
    }
    // El margen descarga MapLibre un poco antes de que la sección entre en pantalla.
    this.nearObserver = new IntersectionObserver(
      (entries) => {
        if (entries.some((entry) => entry.isIntersecting)) {
          this
            .nearObserver
            ?.disconnect();
          void this.loadMap();
        }
      },
      { rootMargin: '600px 0px' },
    );
    this
      .nearObserver
      .observe(this.host.nativeElement);
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this
      .nearObserver
      ?.disconnect();
    this
      .themeObserver
      ?.disconnect();
    this
      .map
      ?.remove();
  }

  /** Cambia de vista. Pulsar la vista activa vuelve a centrarla. */
  show(view: LocationView): void {
    this.view = view;
    this.clearSelection();
    const map = this.readyMap();
    if (map) {
      this
        .zone
        .runOutsideAngular(() => (view === 'hotel' ? this.showHotel(map) : this.showGuests(map)));
    }
  }

  /** Acerca el mapa al país elegido en la lista o en el mapa, y muestra su nombre. */
  focusCountry(code: string): void {
    const map = this.readyMap();
    const country = this.countries.status === 'ready'
      ? this
        .countries
        .countries
        .find((item) => item.code === code)
      : undefined;
    if (!map || !this.maplibre || !country?.center) {
      return;
    }
    this.view = 'guests';
    this.clearSelection();
    this.selected = code;
    const maplibre = this.maplibre;
    const center = country.center;
    this
      .zone
      .runOutsideAngular(() => {
        this.setCountryLayersVisible(map, true);
        map.setFeatureState({ source: GUEST_SOURCE, id: code }, { selected: true });
        this.moveCamera(map, [...center], COUNTRY_ZOOM);
        // Sin focusAfterOpen: la ventana nace donde el mapa aún no ha llegado y, al enfocarla, el navegador
        // desplazaba la página para buscarla. El foco se queda en el país pulsado.
        this.popup = new maplibre.Popup({ offset: 14, className: 'guest-country-popup', focusAfterOpen: false })
          .setLngLat([...center])
          .setText(country.name)
          .addTo(map);
        // Cerrar la ventana también quita la marca del país, salvo que ya se haya elegido otro.
        this
          .popup
          .on('close', () => this
            .zone
            .run(() => {
              if (this.selected === code) {
                this.clearSelection();
              }
            }));
      });
  }

  /** Nombres en el idioma activo, ordenados con sus reglas, y punto del catálogo local de coordenadas. */
  private describe(codes: string[]): GuestCountry[] {
    const countries = codes.map((code) => ({
      code,
      name: countryName(code, this.language),
      center: COUNTRY_CENTERS[code],
    }));
    return sortByCountryName(countries, (country) => country.name, this.language);
  }

  private async loadMap(): Promise<void> {
    this.setStatus('loading');
    try {
      const [maplibre, style] = await Promise.all([
        import('maplibre-gl'),
        this.fetchStyle(),
        loadMapStylesheet(this.document),
      ]);
      if (this.destroyed) {
        return;
      }
      this.maplibre = maplibre;
      // angular.json copia el worker de MapLibre a /maplibre: el paquete no lo encuentra dentro del bundle.
      maplibre.setWorkerUrl(new URL('maplibre/maplibre-gl-worker.mjs', this.document.baseURI).href);
      // Fuera de Angular: los eventos del mapa (mover, zoom, dibujar) no disparan la detección de cambios.
      this
        .zone
        .runOutsideAngular(() => this.createMap(maplibre, style));
    } catch {
      this.setStatus('error');
    }
  }

  private async fetchStyle(): Promise<StyleSpecification> {
    // fetch y no HttpClient: el interceptor de sesión nunca debe enviar el JWT a un servidor externo.
    const response = await fetch(STYLE_URL);
    if (!response.ok) {
      throw new Error(`OpenFreeMap style ${response.status}`);
    }
    return (await response.json()) as StyleSpecification;
  }

  private createMap(maplibre: MapLibre, style: StyleSpecification): void {
    const palette = readPalette(this.host.nativeElement);
    let map: MapLibreMap;
    try {
      map = new maplibre.Map({
        container: this.mapContainer.nativeElement,
        style: prepareStyle(style, palette, this.language),
        center: HOTEL_POSITION,
        zoom: HOTEL_ZOOM,
        // Por debajo de 0 la vista mundial cabe completa también en el ancho de un teléfono.
        minZoom: -1,
        locale: mapLocale((key) => this
          .transloco
          .translate(key)),
        // La rueda del ratón sigue desplazando la página; el mapa pide Ctrl o dos dedos para moverse.
        cooperativeGestures: true,
        dragRotate: false,
        pitchWithRotate: false,
        touchPitch: false,
        maxPitch: 0,
      });
    } catch {
      // Sin WebGL MapLibre no puede crear el mapa. La lista de países y el enlace siguen funcionando.
      this.setStatus('error');
      return;
    }
    this.map = map;
    map.touchZoomRotate.disableRotation();
    map.keyboard.disableRotation();
    const corner: ControlPosition = this.document.documentElement.dir === 'rtl' ? 'top-left' : 'top-right';
    map.addControl(new maplibre.NavigationControl({ showCompass: false }), corner);
    map.addControl(new maplibre.FullscreenControl(), corner);
    this.addHotelMarker(maplibre, map);
    let loaded = false;
    map.on('error', () => {
      // Una tesela que falla después de cargar no invalida el mapa; un estilo que no carga, sí.
      if (!loaded && !map.isStyleLoaded()) {
        this.failMap();
      }
    });
    map.on('webglcontextlost', () => this.failMap());
    map.once('load', () => {
      loaded = true;
      this.addCountryLayers(map, palette);
      this.watchTheme(map);
      this.setStatus('ready');
      // El visitante pudo elegir la vista de clientes mientras el mapa cargaba.
      if (this.view === 'guests') {
        this.showGuests(map, false);
      }
    });
  }

  /** Marcador dorado de Atlan Suites. Es HTML propio, así el nombre se traduce y se estiliza con el tema. */
  private addHotelMarker(maplibre: MapLibre, map: MapLibreMap): void {
    const element = this.document.createElement('div');
    element.className = 'hotel-marker';
    element.setAttribute('role', 'img');
    element.setAttribute('aria-label', this
      .transloco
      .translate('landing.location.hotel.markerLabel'));
    const pin = this.document.createElement('span');
    pin.className = 'hotel-marker__pin';
    const name = this.document.createElement('span');
    name.className = 'hotel-marker__name';
    name.textContent = 'Atlan Suites';
    element.append(pin, name);
    new maplibre.Marker({ element, anchor: 'bottom' })
      .setLngLat(HOTEL_POSITION)
      .addTo(map);
  }

  private addCountryLayers(map: MapLibreMap, palette: MapPalette): void {
    map.addSource(GUEST_SOURCE, {
      type: 'geojson',
      data: countryFeatures(this.countries.status === 'ready' ? this.countries.countries : []),
      promoteId: 'code',
    });
    const paint = pointPaint(palette);
    const selected: ExpressionSpecification = ['boolean', ['feature-state', 'selected'], false];
    // Los puntos van debajo de la primera capa de textos: los nombres del mapa base siguen legibles sobre ellos.
    const firstLabel = map
      .getStyle()
      .layers
      .find((layer) => layer.type === 'symbol')?.id;
    map.addLayer({
      id: GUEST_LAYERS[0]!,
      type: 'circle',
      source: GUEST_SOURCE,
      layout: { visibility: 'none' },
      paint: {
        ...paint[GUEST_LAYERS[0]!],
        'circle-radius': ['interpolate', ['linear'], ['zoom'], 1, 10, 5, 20],
        'circle-opacity': ['case', selected, 0.4, 0.2],
      },
    }, firstLabel);
    map.addLayer({
      id: GUEST_LAYERS[1]!,
      type: 'circle',
      source: GUEST_SOURCE,
      layout: { visibility: 'none' },
      paint: {
        ...paint[GUEST_LAYERS[1]!],
        'circle-radius': ['interpolate', ['linear'], ['zoom'], 1, 5, 5, 8],
        'circle-stroke-width': ['case', selected, 3, 1.5],
      },
    }, firstLabel);
    // Pulsar un punto (o su halo) acerca el mapa a ese país, igual que la lista.
    map.on('click', GUEST_LAYERS, (event) => {
      const code = event.features?.[0]?.properties?.['code'];
      if (typeof code === 'string') {
        this
          .zone
          .run(() => this.focusCountry(code));
      }
    });
    map.on('mouseenter', GUEST_LAYERS, () => (map.getCanvas().style.cursor = 'pointer'));
    map.on('mouseleave', GUEST_LAYERS, () => (map.getCanvas().style.cursor = ''));
  }

  /** Los países pueden llegar antes o después que el mapa: el que termine segundo completa los puntos. */
  private updateCountrySource(): void {
    const source = this
      .readyMap()
      ?.getSource<GeoJSONSource>(GUEST_SOURCE);
    if (source && this.countries.status === 'ready') {
      source.setData(countryFeatures(this.countries.countries));
    }
  }

  /** El tema cambia sin recargar: se vuelven a leer las variables CSS y se repintan las capas. */
  private watchTheme(map: MapLibreMap): void {
    this.themeObserver = new MutationObserver(() => {
      const palette = readPalette(this.host.nativeElement);
      const points = pointPaint(palette);
      for (const layer of map.getStyle().layers) {
        const paint = points[layer.id] ?? basePaint(layer, palette);
        for (const [property, value] of Object.entries(paint)) {
          map.setPaintProperty(layer.id, property as PaintProperty, value);
        }
      }
    });
    this
      .themeObserver
      .observe(this.document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });
  }

  private showHotel(map: MapLibreMap): void {
    this.setCountryLayersVisible(map, false);
    this.moveCamera(map, HOTEL_POSITION, HOTEL_ZOOM);
  }

  private showGuests(map: MapLibreMap, animate = !prefersReducedMotion()): void {
    this.setCountryLayersVisible(map, true);
    map.fitBounds(WORLD_BOUNDS, { padding: 24, animate, duration: 1600 });
  }

  private moveCamera(map: MapLibreMap, center: [number, number], zoom: number): void {
    if (prefersReducedMotion()) {
      map.jumpTo({ center, zoom });
    } else {
      map.flyTo({ center, zoom, speed: 1.4 });
    }
  }

  private setCountryLayersVisible(map: MapLibreMap, visible: boolean): void {
    for (const layer of GUEST_LAYERS) {
      map.setLayoutProperty(layer, 'visibility', visible ? 'visible' : 'none');
    }
  }

  private clearSelection(): void {
    const map = this.readyMap();
    if (map && this.selected) {
      map.setFeatureState({ source: GUEST_SOURCE, id: this.selected }, { selected: false });
    }
    this.selected = undefined;
    const popup = this.popup;
    this.popup = undefined;
    popup?.remove();
  }

  private readyMap(): MapLibreMap | undefined {
    return this.mapStatus === 'ready' ? this.map : undefined;
  }

  private failMap(): void {
    this
      .map
      ?.remove();
    this.map = undefined;
    this.setStatus('error');
  }

  // Los eventos de MapLibre llegan fuera de Angular: el cambio de estado vuelve a entrar para actualizar la vista.
  private setStatus(status: MapStatus): void {
    this
      .zone
      .run(() => (this.mapStatus = status));
  }
}
