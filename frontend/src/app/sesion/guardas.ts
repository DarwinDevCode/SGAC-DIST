import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import type { CodigoRol } from './roles';
import { Sesion } from './sesion';

/** Cada sección se abre con el rol activo que le corresponde (RF-004). La API lo comprueba de nuevo en cada solicitud. */
export function guardaRol(...roles: CodigoRol[]): CanActivateFn {
  return (_ruta, estado) =>
    roles.some((r) => r === inject(Sesion).rol()?.rol) || inject(Router).createUrlTree(['/no-permitido'], { queryParams: { rol: roles.join(','), ruta: estado.url } });
}

/** Sin sesión se va al ingreso; con la contraseña restablecida, a definir una nueva antes que a cualquier otra pantalla. */
export const guardaSesion: CanActivateFn = (_ruta, estado) => {
  const sesion = inject(Sesion);
  const router = inject(Router);
  if (!sesion.usuario()) return router.createUrlTree(['/ingresar'], { queryParams: estado.url === '/' ? {} : { volver: estado.url } });
  return !sesion.usuario()!.debeCambiarClave || router.createUrlTree(['/cambiar-clave']);
};

export const guardaSinSesion: CanActivateFn = () => {
  const sesion = inject(Sesion);
  return !sesion.usuario() || inject(Router).createUrlTree([sesion.inicio()]);
};

/** Cambiar la contraseña necesita una sesión, aunque esté pendiente el cambio obligatorio. */
export const guardaCambioClave: CanActivateFn = () => !!inject(Sesion).usuario() || inject(Router).createUrlTree(['/ingresar']);

export const redirigirInicio: CanActivateFn = () => inject(Router).createUrlTree([inject(Sesion).inicio()]);
