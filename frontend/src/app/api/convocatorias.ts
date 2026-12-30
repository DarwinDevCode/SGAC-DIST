import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { pedirArchivo } from './archivo';
import type { CierrePropuesto, Convocatoria, CorreccionDeConvocatoria, EdicionConvocatoria, OpcionesConvocatoria, Prorroga, ResolucionPorRegistrar, ResumenConvocatoria } from './tipos';

const API = '/api/v1/convocatorias';

/** Convocatorias del servicio Concurso (CU-13 a CU-15). */
@Injectable({ providedIn: 'root' })
export class ApiConvocatorias {
  private readonly http = inject(HttpClient);

  listar(): Observable<ResumenConvocatoria[]> { return this.http.get<ResumenConvocatoria[]>(API); }
  obtener(id: string | number): Observable<Convocatoria> { return this.http.get<Convocatoria>(`${API}/${id}`); }
  publicarResultados(id: number, resolucion: ResolucionPorRegistrar): Observable<Convocatoria> { return this.http.post<Convocatoria>(`${API}/${id}/resultados`, { resolucion }); }
  reporteDeResultados(id: number): Observable<Blob> { return pedirArchivo(this.http, `${API}/${id}/resultados/reporte`); }
  bases(id: number): Observable<Blob> { return pedirArchivo(this.http, `${API}/${id}/bases`); }

  opciones(): Observable<OpcionesConvocatoria> { return this.http.get<OpcionesConvocatoria>(`${API}/opciones`); }
  cierrePropuesto(desde: string): Observable<CierrePropuesto> { return this.http.get<CierrePropuesto>(`${API}/cierre-propuesto`, { params: { desde } }); }
  comprobar(d: EdicionConvocatoria, conBases: boolean): Observable<void> { return this.http.post<void>(`${API}/comprobacion`, d, { params: { conBases } }); }
  guardar(d: EdicionConvocatoria, id?: number): Observable<Convocatoria> {
    return id ? this.http.put<Convocatoria>(`${API}/${id}`, d) : this.http.post<Convocatoria>(API, d);
  }
  subirBases(id: number, archivo: File): Observable<Convocatoria> {
    const cuerpo = new FormData();
    cuerpo.append('archivo', archivo);
    return this.http.put<Convocatoria>(`${API}/${id}/bases`, cuerpo);
  }
  publicar(id: number, d: EdicionConvocatoria): Observable<Convocatoria> { return this.http.post<Convocatoria>(`${API}/${id}/publicacion`, d); }
  prorrogar(id: number, d: Prorroga): Observable<Convocatoria> { return this.http.post<Convocatoria>(`${API}/${id}/prorroga`, d); }
  corregir(id: number, d: CorreccionDeConvocatoria): Observable<Convocatoria> { return this.http.post<Convocatoria>(`${API}/${id}/correccion`, d); }
  retirar(id: number, idOferta: number, motivo: string): Observable<Convocatoria> { return this.http.post<Convocatoria>(`${API}/${id}/retiro`, { idOferta, motivo }); }
  anular(id: number, motivo: string): Observable<Convocatoria> { return this.http.post<Convocatoria>(`${API}/${id}/anulacion`, { motivo }); }
  descartar(id: number): Observable<void> { return this.http.delete<void>(`${API}/${id}`); }
}
