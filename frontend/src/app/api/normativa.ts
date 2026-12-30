import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import type { ActivacionDeReglamento, DiaRegistrado, EdicionDeDia, EdicionDeReglamento, Reglamento, ResumenDeReglamento } from './tipos';

const API = '/api/v1/normativa';

/** Reglamentos y días no laborables (CU-10 a CU-12). */
@Injectable({ providedIn: 'root' })
export class ApiNormativa {
  private readonly http = inject(HttpClient);

  reglamentos(): Observable<ResumenDeReglamento[]> { return this.http.get<ResumenDeReglamento[]>(`${API}/reglamentos`); }
  reglamento(id: string | number): Observable<Reglamento> { return this.http.get<Reglamento>(`${API}/reglamentos/${id}`); }
  copiar(id: number, nombre: string): Observable<Reglamento> { return this.http.post<Reglamento>(`${API}/reglamentos/${id}/copias`, { nombre }); }
  crear(contenido: EdicionDeReglamento['contenido']): Observable<Reglamento> { return this.http.post<Reglamento>(`${API}/reglamentos`, contenido); }
  guardar(id: number, edicion: EdicionDeReglamento): Observable<Reglamento> { return this.http.put<Reglamento>(`${API}/reglamentos/${id}`, edicion); }
  eliminar(id: number): Observable<void> { return this.http.delete<void>(`${API}/reglamentos/${id}`); }
  activar(id: number, d: ActivacionDeReglamento): Observable<Reglamento> { return this.http.post<Reglamento>(`${API}/reglamentos/${id}/activacion`, d); }
  derogar(id: number, vigenteHasta: string | null): Observable<Reglamento> { return this.http.post<Reglamento>(`${API}/reglamentos/${id}/derogacion`, { vigenteHasta }); }

  dias(anio: number): Observable<DiaRegistrado[]> { return this.http.get<DiaRegistrado[]>(`${API}/dias-no-laborables`, { params: { anio } }); }
  guardarDia(d: EdicionDeDia, id?: number): Observable<DiaRegistrado> {
    return id ? this.http.put<DiaRegistrado>(`${API}/dias-no-laborables/${id}`, d) : this.http.post<DiaRegistrado>(`${API}/dias-no-laborables`, d);
  }
  eliminarDia(id: number): Observable<void> { return this.http.delete<void>(`${API}/dias-no-laborables/${id}`); }
}
