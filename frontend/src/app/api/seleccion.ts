import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import type { CierreDeAsignatura, CitacionDePostulante, ConcursoDeAsignatura, ConvocatoriaPorCalificar, DatosDeRubro, EvaluacionDePostulacion, OrdenDeMerito, PaginaPorCalificar } from './tipos';

const API = '/api/v1/seleccion';

/** Trabajo de la comisión de selección (CU-24 a CU-28). */
@Injectable({ providedIn: 'root' })
export class ApiSeleccion {
  private readonly http = inject(HttpClient);

  convocatorias(): Observable<ConvocatoriaPorCalificar[]> { return this.http.get<ConvocatoriaPorCalificar[]>(API); }
  concurso(id: string | number): Observable<ConcursoDeAsignatura> { return this.http.get<ConcursoDeAsignatura>(`${API}/ofertas/${id}`); }
  postulaciones(id: string | number, pagina: number, tamano = 20): Observable<PaginaPorCalificar> {
    return this.http.get<PaginaPorCalificar>(`${API}/ofertas/${id}/postulaciones`, { params: { pagina, tamano } });
  }
  citar(id: string | number, citas: CitacionDePostulante[]): Observable<void> { return this.http.put<void>(`${API}/ofertas/${id}/citaciones`, citas); }
  ordenDeMerito(id: number): Observable<OrdenDeMerito> { return this.http.get<OrdenDeMerito>(`${API}/ofertas/${id}/cierre`); }
  cerrar(id: number, pedido: CierreDeAsignatura): Observable<OrdenDeMerito> { return this.http.post<OrdenDeMerito>(`${API}/ofertas/${id}/cierre`, pedido); }
  evaluacion(id: string | number): Observable<EvaluacionDePostulacion> { return this.http.get<EvaluacionDePostulacion>(`${API}/postulaciones/${id}`); }
  documento(id: number, idDocumento: number): Observable<Blob> { return this.http.get(`${API}/postulaciones/${id}/documentos/${idDocumento}`, { responseType: 'blob' }); }
  calificar(id: number, idComponente: number, rubros: DatosDeRubro[]): Observable<EvaluacionDePostulacion> {
    return this.http.put<EvaluacionDePostulacion>(`${API}/postulaciones/${id}/calificaciones/${idComponente}`, rubros);
  }
  inasistencia(id: number): Observable<EvaluacionDePostulacion> { return this.http.post<EvaluacionDePostulacion>(`${API}/postulaciones/${id}/inasistencia`, null); }
}
