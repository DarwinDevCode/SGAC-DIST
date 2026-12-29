import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import type { Comision, RegistroDeComision, ReemplazoDeIntegrante } from './tipos';

/** Comisión de selección de una convocatoria (CU-23). */
@Injectable({ providedIn: 'root' })
export class ApiComision {
  private readonly http = inject(HttpClient);
  private readonly ruta = (convocatoria: string | number) => `/api/v1/convocatorias/${convocatoria}/comision`;

  obtener(convocatoria: string | number): Observable<Comision> { return this.http.get<Comision>(this.ruta(convocatoria)); }
  registrar(convocatoria: number, d: RegistroDeComision): Observable<Comision> { return this.http.put<Comision>(this.ruta(convocatoria), d); }
  reemplazar(convocatoria: number, d: ReemplazoDeIntegrante): Observable<Comision> { return this.http.post<Comision>(`${this.ruta(convocatoria)}/reemplazos`, d); }
}
