import { ActivatedRoute } from '@angular/router';

// Identifica el área a partir de los segmentos declarados, no de identificadores personales en la URL.
export function basePath(route: ActivatedRoute): string {
  for (const snapshot of route.snapshot.pathFromRoot) {
    const segment = snapshot.routeConfig?.path;
    if (segment === 'admin' || segment === 'operator' || segment === 'worker') {
      return `/${segment}`;
    }
  }
  return '/';
}

export function isAdminArea(route: ActivatedRoute): boolean {
  return basePath(route) === '/admin';
}
