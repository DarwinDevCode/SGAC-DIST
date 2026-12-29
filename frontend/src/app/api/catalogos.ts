import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import type { Asignatura, Carrera, Docente, EdicionAsignatura, EdicionCarrera, EdicionPeriodo, EdicionUnidad, Periodo, Responsable, Unidad } from './tipos';

const API = '/api/v1';
export type TipoEstructura = 'unidades' | 'carreras' | 'asignaturas';

/** Períodos, estructura académica y docentes responsables del servicio Acceso (CU-07 a CU-09). */
@Injectable({ providedIn: 'root' })
export class Catalogos {
  private readonly http = inject(HttpClient);
  private readonly ultimos = signal<Periodo[]>([]);
  /** Se muestra en la cabecera y se actualiza cada vez que se consultan los períodos. */
  readonly vigente = computed(() => this.ultimos().find((p) => p.vigente));

  periodos(): Observable<Periodo[]> { return this.http.get<Periodo[]>(`${API}/periodos`).pipe(tap((p) => this.ultimos.set(p))); }
  guardarPeriodo(d: EdicionPeriodo, id?: number): Observable<Periodo> {
    return id ? this.http.put<Periodo>(`${API}/periodos/${id}`, d) : this.http.post<Periodo>(`${API}/periodos`, d);
  }
  marcarVigente(id: number): Observable<Periodo> { return this.http.put<Periodo>(`${API}/periodos/${id}/vigente`, null); }

  unidades(): Observable<Unidad[]> { return this.http.get<Unidad[]>(`${API}/unidades`); }
  carreras(): Observable<Carrera[]> { return this.http.get<Carrera[]>(`${API}/carreras`); }
  asignaturas(): Observable<Asignatura[]> { return this.http.get<Asignatura[]>(`${API}/asignaturas`); }
  guardar(tipo: TipoEstructura, d: EdicionUnidad | EdicionCarrera | EdicionAsignatura, id?: number): Observable<unknown> {
    return id ? this.http.put(`${API}/${tipo}/${id}`, d) : this.http.post(`${API}/${tipo}`, d);
  }
  cambiarEstado(tipo: TipoEstructura, id: number, activo: boolean): Observable<void> { return this.http.put<void>(`${API}/${tipo}/${id}/estado`, { activo }); }

  docentes(): Observable<Docente[]> { return this.http.get<Docente[]>(`${API}/docentes`); }
  responsables(periodo: number): Observable<Responsable[]> { return this.http.get<Responsable[]>(`${API}/responsables`, { params: { periodo } }); }
  asignarResponsable(idAsignatura: number, idPeriodo: number, idDocente: number | null): Observable<Responsable> {
    return this.http.put<Responsable>(`${API}/responsables`, { idAsignatura, idPeriodo, idDocente });
  }
}
