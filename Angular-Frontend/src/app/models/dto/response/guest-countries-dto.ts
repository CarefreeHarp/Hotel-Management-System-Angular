// Países representados entre los huéspedes (ISO 3166-1 alfa-2, orden alfabético), igual que GuestCountriesDTO.
// Sin cantidades ni datos personales: Angular ubica cada código con su catálogo local de coordenadas.
export interface GuestCountriesDTO {
  countries: string[];
}
