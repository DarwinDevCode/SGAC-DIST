import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { pedirArchivo } from './archivo';
import type { CambioDeResultado, ConvocatoriaPorRevisar, CorreccionDeAdmision, DocumentoRevisado, PaginaPorRevisar, RequisitoVerificado, RevisionDePostulacion } from './tipos';

const API = '/api/v1/revision/postulaciones';

/** Postulaciones a cargo del coordinador o del docente que ingresó (CU-20 a CU-22). */
@Injectable({ providedIn: 'root' })
export class ApiRevision {
  private readonly http = inject(HttpClient);

  /** Los filtros vacíos no se envían. */
  listar(filtro: Record<string, string | number>): Observable<PaginaPorRevisar> {
    return this.http.get<PaginaPorRevisar>(API, { params: Object.fromEntries(Object.entries(filtro).filter(([, v]) => v !== '')) });
  }
  convocatorias(): Observable<ConvocatoriaPorRevisar[]> { return this.http.get<ConvocatoriaPorRevisar[]>(`${API}/convocatorias`); }
  obtener(id: string | number): Observable<RevisionDePostulacion> { return this.http.get<RevisionDePostulacion>(`${API}/${id}`); }
  documento(id: number, idDocumento: number): Observable<Blob> { return pedirArchivo(this.http, `${API}/${id}/documentos/${idDocumento}`); }

  revisarDocumentos(id: number, revisados: DocumentoRevisado[]): Observable<RevisionDePostulacion> {
    return this.http.put<RevisionDePostulacion>(`${API}/${id}/documentos`, revisados);
  }
  verificarRequisitos(id: number, verificados: RequisitoVerificado[]): Observable<RevisionDePostulacion> {
    return this.http.put<RevisionDePostulacion>(`${API}/${id}/requisitos`, verificados);
  }
  decidirAdmision(id: number, admitida: boolean, motivo: string | null): Observable<RevisionDePostulacion> {
    return this.http.post<RevisionDePostulacion>(`${API}/${id}/admision`, { admitida, motivo });
  }
  /** A quiénes les cambiaría el resultado; no guarda nada. */
  previaDeCorreccion(id: number, pedido: CorreccionDeAdmision): Observable<CambioDeResultado[]> { return this.http.post<CambioDeResultado[]>(`${API}/${id}/correcciones/previa`, pedido); }
  corregir(id: number, pedido: CorreccionDeAdmision): Observable<RevisionDePostulacion> { return this.http.post<RevisionDePostulacion>(`${API}/${id}/correcciones`, pedido); }
  registrarAval(id: number, favorable: boolean, observacion: string): Observable<RevisionDePostulacion> {
    return this.http.put<RevisionDePostulacion>(`${API}/${id}/aval`, { favorable, observacion });
  }
}
