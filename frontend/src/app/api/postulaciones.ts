import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import type { CondicionesDeInscripcion, DatosPostulacion, Postulacion } from './tipos';

const API = '/api/v1/postulaciones';

/** Postulaciones de quien ingresó (CU-16). */
@Injectable({ providedIn: 'root' })
export class ApiPostulaciones {
  private readonly http = inject(HttpClient);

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
