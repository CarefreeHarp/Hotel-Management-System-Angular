// País de origen de los clientes: códigos ISO 3166-1 alfa-2. ZZ significa «sin informar», igual que en el backend.
export const UNKNOWN_COUNTRY = 'ZZ';

// Los mismos 249 códigos que acepta el backend (Locale.getISOCountries de Java). Los nombres no se guardan aquí:
// Intl.DisplayNames los da en el idioma activo, así no pesan 249 textos por cada uno de los ocho idiomas.
export const COUNTRY_CODES: readonly string[] = (
  'AD AE AF AG AI AL AM AO AQ AR AS AT AU AW AX AZ BA BB BD BE BF BG BH BI BJ BL BM BN BO BQ BR ' +
  'BS BT BV BW BY BZ CA CC CD CF CG CH CI CK CL CM CN CO CR CU CV CW CX CY CZ DE DJ DK DM DO DZ EC ' +
  'EE EG EH ER ES ET FI FJ FK FM FO FR GA GB GD GE GF GG GH GI GL GM GN GP GQ GR GS GT GU GW GY HK ' +
  'HM HN HR HT HU ID IE IL IM IN IO IQ IR IS IT JE JM JO JP KE KG KH KI KM KN KP KR KW KY KZ LA LB ' +
  'LC LI LK LR LS LT LU LV LY MA MC MD ME MF MG MH MK ML MM MN MO MP MQ MR MS MT MU MV MW MX MY MZ ' +
  'NA NC NE NF NG NI NL NO NP NR NU NZ OM PA PE PF PG PH PK PL PM PN PR PS PT PW PY QA RE RO RS RU ' +
  'RW SA SB SC SD SE SG SH SI SJ SK SL SM SN SO SR SS ST SV SX SY SZ TC TD TF TG TH TJ TK TL TM TN ' +
  'TO TR TT TV TW TZ UA UG UM US UY UZ VA VC VE VG VI VN VU WF WS YE YT ZA ZM ZW'
).split(' ');

const displayNames = new Map<string, Intl.DisplayNames | null>();

/** Nombre del país en el idioma indicado. Sin soporte del navegador, devuelve el código. */
export function countryName(code: string, language: string): string {
  if (!displayNames.has(language)) {
    try {
      displayNames.set(language, new Intl.DisplayNames([language], { type: 'region', fallback: 'code' }));
    } catch {
      displayNames.set(language, null);
    }
  }
  return displayNames.get(language)?.of(code) ?? code;
}

/** Compara nombres de país con las reglas de orden del idioma activo (tildes, alfabetos no latinos). */
export function sortByCountryName<T>(items: readonly T[], name: (item: T) => string, language: string): T[] {
  const collator = new Intl.Collator(language);
  return [...items].sort((first, second) => collator.compare(name(first), name(second)));
}

/** Opciones del formulario ordenadas por nombre en el idioma activo; «sin informar» va primero. */
export function countryOptions(language: string, unknownLabel: string): { value: string; label: string }[] {
  const named = COUNTRY_CODES.map((code) => ({ value: code, label: countryName(code, language) }));
  return [
    { value: UNKNOWN_COUNTRY, label: unknownLabel },
    ...sortByCountryName(named, (option) => option.label, language),
  ];
}
