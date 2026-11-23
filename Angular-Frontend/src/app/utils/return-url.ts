// Ruta a la que vuelve el usuario después de iniciar sesión (por ejemplo, su selección del asistente en /book-now).
// Solo se aceptan rutas de esta aplicación: una barra inicial, sin «//» ni «/\» que el navegador
// interpretaría como otro dominio. Así returnUrl no puede llevar a un sitio externo.
export function safeReturnUrl(value: string | null | undefined): string | undefined {
  if (!value || !value.startsWith('/') || value.startsWith('//') || value.startsWith('/\\')) {
    return undefined;
  }
  return value;
}
