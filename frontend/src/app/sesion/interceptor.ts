import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { leerProblema } from '../api/problema';
import { Sesion } from './sesion';

const conToken = (s: HttpRequest<unknown>, token: string): HttpRequest<unknown> => s.clone({ setHeaders: { Authorization: `Bearer ${token}` } });

/** Agrega el token. Si venció, lo renueva y repite la solicitud una vez; si la sesión terminó, vuelve al ingreso. */
export const interceptorSesion: HttpInterceptorFn = (solicitud, siguiente) => {
  const sesion = inject(Sesion);
  const router = inject(Router);
  const token = sesion.token;
  if (!token || !solicitud.url.startsWith('/api/') || solicitud.url.endsWith('/sesion/renovacion')) return siguiente(solicitud);
  return siguiente(conToken(solicitud, token)).pipe(catchError((e: unknown) => {
    if (!(e instanceof HttpErrorResponse) || e.status !== 401) return throwError(() => e);
    return sesion.renovar().pipe(
      catchError((fallo) => {
        if (leerProblema(fallo).estado === 401) void router.navigate(['/ingresar'], { queryParams: { mensaje: 'vencida', volver: router.url } });
        return throwError(() => fallo);
      }),
      switchMap((nuevo) => siguiente(conToken(solicitud, nuevo))),
    );
  }));
};
