import type { FeatureCollection, Point } from 'geojson';
// Solo tipos: se borran al compilar. MapLibre se descarga aparte con import() al acercarse a la sección.
import type { LayerSpecification, StyleSpecification } from 'maplibre-gl';

// Ubicación ficticia de Atlan Suites junto a Marina Bay, Singapur [longitud, latitud].
export const HOTEL_POSITION: [number, number] = [103.858, 1.2915];
export const HOTEL_ZOOM = 15;
// Vista mundial de «Ubicación de nuestros clientes»: se ajusta al ancho del mapa.
export const WORLD_BOUNDS: [[number, number], [number, number]] = [[-168, -50], [178, 72]];
// Al elegir un país el mapa se acerca a su punto para verlo con más detalle.
export const COUNTRY_ZOOM = 4.5;
// Estilo vectorial gratuito y sin clave de OpenFreeMap. La atribución viene en su TileJSON y MapLibre la muestra.
export const STYLE_URL = 'https://tiles.openfreemap.org/styles/positron';
export const GUEST_SOURCE = 'guest-countries';
export const GUEST_LAYERS = ['guest-countries-halo', 'guest-countries-point'];

/** País representado en la sección: código ISO, nombre en el idioma activo y su punto del catálogo local. */
export interface GuestCountry {
  code: string;
  name: string;
  center: readonly [number, number] | undefined;
}

/** Colores del mapa. Se leen de las variables CSS del componente, que cambian con el tema claro u oscuro. */
export interface MapPalette {
  land: string;
  landAlt: string;
  building: string;
  water: string;
  waterLabel: string;
  road: string;
  roadCasing: string;
  boundary: string;
  label: string;
  labelStrong: string;
  labelHalo: string;
  point: string;
  pointStroke: string;
}

const PALETTE_VARIABLES: Record<keyof MapPalette, string> = {
  land: '--map-land',
  landAlt: '--map-land-alt',
  building: '--map-building',
  water: '--map-water',
  waterLabel: '--map-water-label',
  road: '--map-road',
  roadCasing: '--map-road-casing',
  boundary: '--map-boundary',
  label: '--map-label',
  labelStrong: '--map-label-strong',
  labelHalo: '--map-label-halo',
  point: '--map-point',
  pointStroke: '--map-point-stroke',
};

export function readPalette(element: Element): MapPalette {
  const style = getComputedStyle(element);
  const entries = Object
    .entries(PALETTE_VARIABLES)
    .map(([key, variable]) => [key, style
      .getPropertyValue(variable)
      .trim()]);
  return Object.fromEntries(entries) as MapPalette;
}

/**
 * Colores del hotel para una capa del estilo base, según su tipo y su capa de OpenMapTiles.
 * Clasificar por source-layer y no por id resiste cambios menores en el estilo de OpenFreeMap.
 */
export function basePaint(layer: LayerSpecification, palette: MapPalette): Record<string, string> {
  const source = 'source-layer' in layer ? layer['source-layer'] : undefined;
  // Los escudos de carreteras son iconos con texto propio: conservan sus colores.
  if (layer.id.includes('shield')) {
    return {};
  }
  switch (layer.type) {
    case 'background':
      return { 'background-color': palette.land };
    case 'fill':
      if (source === 'water') {
        return { 'fill-color': palette.water };
      }
      if (source === 'building') {
        return { 'fill-color': palette.building, 'fill-outline-color': palette.building };
      }
      return { 'fill-color': source === 'transportation' || source === 'aeroway' ? palette.road : palette.landAlt };
    case 'line':
      if (source === 'waterway') {
        return { 'line-color': palette.water };
      }
      if (source === 'boundary') {
        return { 'line-color': palette.boundary };
      }
      return { 'line-color': layer.id.includes('casing') ? palette.roadCasing : palette.road };
    case 'symbol':
      if (source === 'water_name' || source === 'waterway') {
        return { 'text-color': palette.waterLabel, 'text-halo-color': palette.labelHalo };
      }
      if (source === 'place' && /country|state|city/.test(layer.id)) {
        return { 'text-color': palette.labelStrong, 'text-halo-color': palette.labelHalo };
      }
      return { 'text-color': palette.label, 'text-halo-color': palette.labelHalo };
    default:
      return {};
  }
}

/** Pintura de los puntos de los países, también al cambiar de tema. */
export function pointPaint(palette: MapPalette): Record<string, Record<string, string>> {
  return {
    'guest-countries-halo': { 'circle-color': palette.point },
    'guest-countries-point': { 'circle-color': palette.point, 'circle-stroke-color': palette.pointStroke },
  };
}

/**
 * Prepara el estilo descargado: colores del hotel y nombres en el idioma de la página cuando las
 * teselas lo tienen. Árabe y hebreo usan la forma latina: las fuentes del estilo no traen esos alfabetos.
 */
export function prepareStyle(style: StyleSpecification, palette: MapPalette, language: string): StyleSpecification {
  const localName = language === 'ar' || language === 'he'
    ? ['coalesce', ['get', 'name:latin'], ['get', 'name']]
    : ['coalesce', ['get', `name:${language}`], ['get', 'name:latin'], ['get', 'name']];
  for (const layer of style.layers) {
    const paint = basePaint(layer, palette);
    if (Object.keys(paint).length) {
      Object.assign(layer, { paint: { ...('paint' in layer ? layer.paint : {}), ...paint } });
    }
    if (layer.type === 'symbol' && JSON
      .stringify(layer.layout?.['text-field'] ?? '')
      .includes('"name')) {
      Object.assign(layer, { layout: { ...layer.layout, 'text-field': localName } });
    }
  }
  return style;
}

/** Un punto por país representado. promoteId usa el código como id para marcar el país elegido. */
export function countryFeatures(countries: readonly GuestCountry[]): FeatureCollection<Point, { code: string; name: string }> {
  return {
    type: 'FeatureCollection',
    features: countries
      .filter((country) => country.center)
      .map((country) => ({
        type: 'Feature',
        geometry: { type: 'Point', coordinates: [...country.center!] },
        properties: { code: country.code, name: country.name },
      })),
  };
}

/** Textos de los controles de MapLibre traducidos con Transloco. Cambiar de idioma recarga la página. */
export function mapLocale(translate: (key: string) => string): Record<string, string> {
  return {
    'NavigationControl.ZoomIn': translate('landing.location.controls.zoomIn'),
    'NavigationControl.ZoomOut': translate('landing.location.controls.zoomOut'),
    'NavigationControl.ResetBearing': translate('landing.location.controls.resetBearing'),
    'FullscreenControl.Enter': translate('landing.location.controls.fullscreenEnter'),
    'FullscreenControl.Exit': translate('landing.location.controls.fullscreenExit'),
    'AttributionControl.ToggleAttribution': translate('landing.location.controls.toggleAttribution'),
    'AttributionControl.MapFeedback': translate('landing.location.controls.mapFeedback'),
    'Map.Title': translate('landing.location.controls.mapTitle'),
    'Marker.Title': translate('landing.location.controls.markerTitle'),
    'Popup.Close': translate('landing.location.controls.popupClose'),
    'CooperativeGesturesHandler.WindowsHelpText': translate('landing.location.controls.windowsHelp'),
    'CooperativeGesturesHandler.MacHelpText': translate('landing.location.controls.macHelp'),
    'CooperativeGesturesHandler.MobileHelpText': translate('landing.location.controls.mobileHelp'),
  };
}

/** Hoja de estilos de MapLibre (angular.json la genera sin insertarla). Se agrega una sola vez. */
export function loadMapStylesheet(document: Document): Promise<void> {
  const href = new URL('maplibre-gl.css', document.baseURI).href;
  if (document.querySelector(`link[href="${href}"]`)) {
    return Promise.resolve();
  }
  return new Promise((resolve, reject) => {
    const link = document.createElement('link');
    link.rel = 'stylesheet';
    link.href = href;
    link.onload = () => resolve();
    link.onerror = () => reject(new Error('maplibre-gl.css'));
    document.head.appendChild(link);
  });
}
