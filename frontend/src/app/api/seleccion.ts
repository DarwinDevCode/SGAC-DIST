import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { pedirArchivo } from './archivo';
import type { ActasPedidas, CierreDeAsignatura, CitacionDePostulante, ConcursoDeAsignatura, ConvocatoriaPorCalificar, CorreccionDeCalificacion, DatosDeRubro, EvaluacionDePostulacion, OrdenDeMerito, PaginaPorCalificar } from './tipos';

const API = '/api/v1/seleccion';

/** Trabajo de la comisión de selección (CU-24 a CU-28, CU-30). */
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
  acta(id: number): Observable<Blob> { return pedirArchivo(this.http, `${API}/ofertas/${id}/acta`); }
  generarActas(idConvocatoria: number): Observable<ActasPedidas> { return this.http.post<ActasPedidas>(`${API}/convocatorias/${idConvocatoria}/actas`, null); }
  evaluacion(id: string | number): Observable<EvaluacionDePostulacion> { return this.http.get<EvaluacionDePostulacion>(`${API}/postulaciones/${id}`); }
  documento(id: number, idDocumento: number): Observable<Blob> { return pedirArchivo(this.http, `${API}/postulaciones/${id}/documentos/${idDocumento}`); }
  calificar(id: number, idComponente: number, rubros: DatosDeRubro[]): Observable<EvaluacionDePostulacion> {
    return this.http.put<EvaluacionDePostulacion>(`${API}/postulaciones/${id}/calificaciones/${idComponente}`, rubros);
  }
  /** Cómo quedaría el orden de mérito; no guarda nada. */
  previaDeCorreccion(id: number, pedido: CorreccionDeCalificacion): Observable<OrdenDeMerito> { return this.http.post<OrdenDeMerito>(`${API}/postulaciones/${id}/correcciones/previa`, pedido); }
  corregir(id: number, pedido: CorreccionDeCalificacion): Observable<EvaluacionDePostulacion> { return this.http.post<EvaluacionDePostulacion>(`${API}/postulaciones/${id}/correcciones`, pedido); }
  inasistencia(id: number): Observable<EvaluacionDePostulacion> { return this.http.post<EvaluacionDePostulacion>(`${API}/postulaciones/${id}/inasistencia`, null); }
}
