// Transiciones que el CSS no puede disparar: Angular reutiliza el elemento y solo cambia su contenido,
// así que una animación CSS de entrada no vuelve a ejecutarse. Todas respetan la preferencia de movimiento reducido.

/** true si el sistema pide reducir el movimiento: las transiciones se omiten o terminan al instante. */
export function prefersReducedMotion(): boolean {
  return window
    .matchMedia('(prefers-reduced-motion: reduce)')
    .matches;
}

/** Fundido de entrada sobre un elemento que ya está en pantalla, por ejemplo al cambiar su contenido. */
export function fadeIn(element: HTMLElement | undefined, duration: number): void {
  if (!element || prefersReducedMotion()) {
    return;
  }
  element.animate([{ opacity: 0 }, { opacity: 1 }], { duration, easing: 'ease-out' });
}
