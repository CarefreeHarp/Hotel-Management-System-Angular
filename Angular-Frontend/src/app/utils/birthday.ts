// Cumpleaños opcional de la cuenta: día y mes, sin año. Los formularios lo guardan como texto ('' = sin elegir).

// Días máximos de cada mes. Febrero admite el 29: en los años no bisiestos se celebra el 28.
export const DAYS_IN_MONTH = [31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];

export interface BirthdayPayload {
  birthdayMonth?: number;
  birthdayDay?: number;
}

/** Campos para la petición. Si falta el día o el mes no se envía nada y el backend deja el cumpleaños vacío. */
export function birthdayPayload(month: string, day: string): BirthdayPayload {
  return month && day ? { birthdayMonth: Number(month), birthdayDay: Number(day) } : {};
}

/** Valores del formulario a partir de lo guardado en la cuenta. */
export function birthdayFormValue(month: number | undefined, day: number | undefined): { birthdayMonth: string; birthdayDay: string } {
  return { birthdayMonth: month ? String(month) : '', birthdayDay: day ? String(day) : '' };
}
