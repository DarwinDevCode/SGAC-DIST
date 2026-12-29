import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import type { ClaveTemporal, Cuenta, CuentaCreada, EdicionCuenta, EntradaHistorial, NuevoRol, PaginaCuenta, RegistroEstudiante } from './tipos';

const RUTA = '/api/v1/cuentas';
export interface FiltroCuentas { texto: string; rol: string; activa: string; pagina: number; }

/** Cuentas y roles del servicio Acceso (CU-04 a CU-06). */
@Injectable({ providedIn: 'root' })
export class Cuentas {
  private readonly http = inject(HttpClient);

  buscar(f: FiltroCuentas): Observable<PaginaCuenta> {
    const params: Record<string, string | number> = { pagina: f.pagina, tamano: 10 };
    if (f.texto.trim()) params['texto'] = f.texto.trim();
    if (f.rol) params['rol'] = f.rol;
    if (f.activa) params['activa'] = f.activa;
    return this.http.get<PaginaCuenta>(RUTA, { params });
  }
  registrarEstudiante(d: RegistroEstudiante): Observable<void> { return this.http.post<void>(`${RUTA}/estudiantes`, d); }
  una(id: number): Observable<Cuenta> { return this.http.get<Cuenta>(`${RUTA}/${id}`); }
  crear(d: EdicionCuenta): Observable<CuentaCreada> { return this.http.post<CuentaCreada>(RUTA, d); }
  actualizar(id: number, d: EdicionCuenta): Observable<Cuenta> { return this.http.put<Cuenta>(`${RUTA}/${id}`, d); }
  cambiarEstado(id: number, activa: boolean): Observable<Cuenta> { return this.http.put<Cuenta>(`${RUTA}/${id}/estado`, { activa }); }
  restablecerClave(id: number): Observable<ClaveTemporal> { return this.http.post<ClaveTemporal>(`${RUTA}/${id}/clave`, null); }
  agregarRol(id: number, r: NuevoRol): Observable<Cuenta> { return this.http.post<Cuenta>(`${RUTA}/${id}/roles`, r); }
  retirarRol(id: number, idAsignacion: number): Observable<Cuenta> { return this.http.delete<Cuenta>(`${RUTA}/${id}/roles/${idAsignacion}`); }
  historial(id: number): Observable<EntradaHistorial[]> { return this.http.get<EntradaHistorial[]>(`${RUTA}/${id}/historial`); }
}
