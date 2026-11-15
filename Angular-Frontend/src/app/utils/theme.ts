// Tema visual de la interfaz. Igual que el idioma, es una preferencia de este navegador:
// localStorage no guarda identidad ni sesión, solo "dark" o "light".
export type AppTheme = 'dark' | 'light';

const STORAGE_KEY = 'atlan-theme';

/** Tema guardado en este navegador. Sin uno válido, o con el almacenamiento bloqueado, oscuro. */
export function savedTheme(): AppTheme {
  try {
    return localStorage.getItem(STORAGE_KEY) === 'light' ? 'light' : 'dark';
  } catch {
    return 'dark';
  }
}

/** Aplica el tema al documento. Las variables de styles/_theme.scss cambian con este atributo. */
export function applyTheme(theme: AppTheme): void {
  document.documentElement.setAttribute('data-theme', theme);
}

/** Guarda y aplica el tema sin recargar la página. Devuelve el tema activo. */
export function changeTheme(theme: AppTheme): AppTheme {
  try {
    localStorage.setItem(STORAGE_KEY, theme);
  } catch {
    // Con el almacenamiento bloqueado el cambio vale hasta recargar.
  }
  applyTheme(theme);
  return theme;
}
