// Igual que DecorationMotif del backend. No se muestra como texto: cada valor elige un SVG de public/images/ornaments.
export type DecorationMotif = 'BIRTHDAY' | 'HALLOWEEN' | 'CHRISTMAS' | 'NEW_YEAR';

// GET /account/decoration: motivo de la cuenta en la fecha hotelera. Falta en un día ordinario.
export interface DecorationDTO {
  date: string;
  motif?: DecorationMotif;
}
