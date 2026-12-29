import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { pedirArchivo } from './archivo';
import type { CondicionesDeInscripcion, DatosPostulacion, PaginaPostulaciones, Postulacion } from './tipos';

const API = '/api/v1/postulaciones';

/** Postulaciones de quien ingresó (CU-16 a CU-19). */
@Injectable({ providedIn: 'root' })
export class ApiPostulaciones {
  private readonly http = inject(HttpClient);

  listar(pagina: number): Observable<PaginaPostulaciones> { return this.http.get<PaginaPostulaciones>(API, { params: { pagina } }); }
  obtener(id: string | number): Observable<Postulacion> { return this.http.get<Postulacion>(`${API}/${id}`); }
  documento(id: number, idDocumento: number): Observable<Blob> { return pedirArchivo(this.http, `${API}/${id}/documentos/${idDocumento}`); }

  reemplazar(id: number, idDocumento: number, archivo: File): Observable<Postulacion> {
    const cuerpo = new FormData();
    cuerpo.append('archivo', archivo, archivo.name);
    return this.http.post<Postulacion>(`${API}/${id}/documentos/${idDocumento}/reemplazo`, cuerpo);
  }

  desistir(id: number, motivo: string): Observable<Postulacion> { return this.http.post<Postulacion>(`${API}/${id}/desistimiento`, { motivo }); }

  condiciones(idConvocatoria: string | number): Observable<CondicionesDeInscripcion> {
    return this.http.get<CondicionesDeInscripcion>(`${API}/condiciones`, { params: { idConvocatoria } });
  }

  /** Los datos y los archivos viajan juntos: o se registra todo o no se registra nada. */
  enviar(datos: Omit<DatosPostulacion, 'documentos'>, archivos: Map<number, File>): Observable<Postulacion> {
    const cuerpo = new FormData();
    cuerpo.append('datos', new Blob([JSON.stringify({ ...datos, documentos: [...archivos.keys()] })], { type: 'application/json' }));
    archivos.forEach((a) => cuerpo.append('archivos', a, a.name));
    return this.http.post<Postulacion>(API, cuerpo);
  }
}
