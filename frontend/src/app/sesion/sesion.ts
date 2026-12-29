import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, catchError, finalize, firstValueFrom, map, of, shareReplay, tap, throwError } from 'rxjs';
import type { ConfiguracionAcceso, SesionIniciada } from '../api/tipos';
import { leerProblema } from '../api/problema';
import { inicioDe } from './roles';

const RUTA = '/api/v1/sesion';
/** Solo indica que hubo una sesión, para no pedir la renovación a quien nunca ingresó. No contiene datos. */
const MARCA = 'sgac:sesion';

/**
 * Sesión de la persona. El token queda solo en memoria y la renovación, en una cookie que el código de la página no puede leer
 * (ADR-004). Al recargar, la sesión se recupera con esa cookie.
 */
@Injectable({ providedIn: 'root' })
export class Sesion {
  private readonly http = inject(HttpClient);
  private readonly datos = signal<SesionIniciada | null>(null);
  private renovacion?: Observable<string>;

  readonly usuario = this.datos.asReadonly();
  readonly roles = computed(() => this.datos()?.roles ?? []);
  readonly rol = computed(() => this.roles().find((r) => r.idAsignacion === this.datos()?.idAsignacionActiva));
  readonly inicio = computed(() => inicioDe(this.rol()?.rol));
  /** Verdadero si al abrir la página no se pudo comprobar la sesión porque el servicio no respondió. */
  readonly sinServicio = signal(false);

  get token(): string | undefined { return this.datos()?.token; }

  /** Se ejecuta antes de mostrar la primera pantalla. */
  async restaurar(): Promise<void> {
    if (!this.marcada()) return;
    await firstValueFrom(this.renovar().pipe(catchError((e) => {
      this.sinServicio.set(leerProblema(e).estado !== 401);
      return of('');
    })));
  }

  ingresar(correo: string, clave: string): Observable<SesionIniciada> { return this.http.post<SesionIniciada>(RUTA, { correo, clave }).pipe(tap((s) => this.abrir(s))); }
  cambiarRol(idAsignacion: number): Observable<SesionIniciada> { return this.http.put<SesionIniciada>(`${RUTA}/rol`, { idAsignacion }).pipe(tap((s) => this.abrir(s))); }
  cambiarClave(actual: string, clave: string, confirmacion: string): Observable<SesionIniciada> {
    return this.http.put<SesionIniciada>(`${RUTA}/clave`, { actual, clave, confirmacion }).pipe(tap((s) => this.abrir(s)));
  }
  configuracion(): Observable<ConfiguracionAcceso> { return this.http.get<ConfiguracionAcceso>(`${RUTA}/configuracion`); }

  /** Pide un token nuevo. Si varias solicitudes lo necesitan a la vez, todas esperan la misma respuesta. */
  renovar(): Observable<string> {
    this.renovacion ??= this.http.post<SesionIniciada>(`${RUTA}/renovacion`, null).pipe(
      tap((s) => this.abrir(s)),
      map((s) => s.token),
      catchError((e) => {
        if (leerProblema(e).estado === 401) this.olvidar();
        return throwError(() => e);
      }),
      finalize(() => (this.renovacion = undefined)),
      shareReplay(1),
    );
    return this.renovacion;
  }

  cerrar(): Observable<void> { return this.http.delete<void>(RUTA).pipe(tap(() => this.olvidar())); }

  private abrir(s: SesionIniciada): void {
    this.datos.set(s);
    this.sinServicio.set(false);
    try { localStorage.setItem(MARCA, '1'); } catch { /* sin almacenamiento, la sesión no se recupera al recargar */ }
  }
  private olvidar(): void {
    this.datos.set(null);
    try { localStorage.removeItem(MARCA); } catch { /* nada que borrar */ }
  }
  private marcada(): boolean {
    try { return localStorage.getItem(MARCA) === '1'; } catch { return false; }
  }
}
