import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable } from 'rxjs';
import { pedirArchivo } from './archivo';
import type {
  Actividad, AutorizacionDeCertificados, Avance, Ayudantia, CambioDeDocente, Cierre, DatosActividad, Designacion, HechoDeAyudantia, Informe, NuevaSesion, NuevaTerminacion, NuevoIncumplimiento, NuevoInformeFinal,
  OpcionesDeActividad, PaginaActividades, PaginaAyudantias, PaginaCertificados, PaginaInformes, PaginaPorDesignar, PeriodosDeInforme, PropuestaDeDesignacion, Reemplazos, ResumenAyudantia, RevisionDeActividades, RevisionDeInforme, SemanaPlanificada,
} from './tipos';

const API = '/api/v1/ayudantias';

/** Ayudantías, desde la designación hasta el certificado (CU-31 a CU-44). */
@Injectable({ providedIn: 'root' })
export class ApiAyudantias {
  private readonly http = inject(HttpClient);
  /** Las del estudiante que ingresó. Con una, además es ayudante de cátedra. */
  readonly propias = signal<ResumenAyudantia[]>([]);

  /** Los filtros vacíos no se envían. */
  listar(filtros: Record<string, string | number>): Observable<PaginaAyudantias> { return this.http.get<PaginaAyudantias>(API, { params: conValor(filtros) }); }
  porDesignar(filtros: Record<string, string | number>): Observable<PaginaPorDesignar> { return this.http.get<PaginaPorDesignar>(`${API}/por-designar`, { params: conValor(filtros) }); }
  propuesta(idPostulacion: string | number): Observable<PropuestaDeDesignacion> { return this.http.get<PropuestaDeDesignacion>(`${API}/por-designar/${idPostulacion}`); }
  designar(d: Designacion): Observable<Ayudantia> { return this.http.post<Ayudantia>(API, d); }
  reporteDeHoras(id: number, desde: string, hasta: string): Observable<Blob> { return pedirArchivo(this.http, `${API}/${id}/reporte-de-horas?desde=${desde}&hasta=${hasta}`); }
  historial(idEstudiante: string | number): Observable<HechoDeAyudantia[]> { return this.http.get<HechoDeAyudantia[]>(`${API}/historial/${idEstudiante}`); }
  obtener(id: string | number): Observable<Ayudantia> { return this.http.get<Ayudantia>(`${API}/${id}`); }
  cambiarDocente(id: number, d: CambioDeDocente): Observable<Ayudantia> { return this.http.post<Ayudantia>(`${API}/${id}/docentes`, d); }

  planificacion(id: number, dia = ''): Observable<SemanaPlanificada> { return this.http.get<SemanaPlanificada>(`${API}/${id}/planificacion`, { params: conValor({ dia }) }); }
  planificar(id: number, semana: string, sesiones: NuevaSesion[]): Observable<SemanaPlanificada> { return this.http.put<SemanaPlanificada>(`${API}/${id}/planificacion/${semana}`, sesiones); }
  avance(id: number): Observable<Avance> { return this.http.get<Avance>(`${API}/${id}/avance`); }

  opciones(): Observable<OpcionesDeActividad> { return this.http.get<OpcionesDeActividad>(`${API}/actividades/opciones`); }
  actividades(filtros: Record<string, string | number>): Observable<PaginaActividades> { return this.http.get<PaginaActividades>(`${API}/actividades`, { params: conValor(filtros) }); }
  actividad(id: string | number): Observable<Actividad> { return this.http.get<Actividad>(`${API}/actividades/${id}`); }
  evidencia(id: number, idArchivo: number): Observable<Blob> { return pedirArchivo(this.http, `${API}/actividades/${id}/evidencias/${idArchivo}`); }
  registrar(idAyudantia: number, datos: DatosActividad, archivos: File[]): Observable<Actividad> { return this.http.post<Actividad>(`${API}/${idAyudantia}/actividades`, conArchivos(datos, archivos)); }
  corregir(id: number, datos: DatosActividad, archivos: File[]): Observable<Actividad> { return this.http.put<Actividad>(`${API}/actividades/${id}`, conArchivos(datos, archivos)); }
  revisarActividades(r: RevisionDeActividades): Observable<void> { return this.http.post<void>(`${API}/actividades/revision`, r); }

  periodosDeInforme(id: number): Observable<PeriodosDeInforme> { return this.http.get<PeriodosDeInforme>(`${API}/${id}/informes`); }
  informes(filtros: Record<string, string | number>): Observable<PaginaInformes> { return this.http.get<PaginaInformes>(`${API}/informes`, { params: conValor(filtros) }); }
  informe(id: string | number): Observable<Informe> { return this.http.get<Informe>(`${API}/informes/${id}`); }
  enviarInforme(idAyudantia: number, desde: string, resumen: string): Observable<Informe> { return this.http.post<Informe>(`${API}/${idAyudantia}/informes`, { desde, resumen }); }
  corregirInforme(id: number, resumen: string, revision: number): Observable<Informe> { return this.http.put<Informe>(`${API}/informes/${id}`, { resumen, revision }); }
  revisarInforme(id: number, r: RevisionDeInforme): Observable<Informe> { return this.http.post<Informe>(`${API}/informes/${id}/revision`, r); }

  cierre(id: number): Observable<Cierre> { return this.http.get<Cierre>(`${API}/${id}/cierre`); }
  incumplio(id: number, n: NuevoIncumplimiento): Observable<Cierre> { return this.http.post<Cierre>(`${API}/${id}/incumplimientos`, n); }
  terminar(id: number, datos: NuevaTerminacion, archivo: File | null): Observable<Cierre> {
    const cuerpo = conDatos(datos);
    if (archivo) cuerpo.append('archivo', archivo, archivo.name);
    return this.http.post<Cierre>(`${API}/${id}/terminacion`, cuerpo);
  }
  respaldo(id: number): Observable<Blob> { return pedirArchivo(this.http, `${API}/${id}/terminacion/respaldo`); }
  reemplazos(id: string | number): Observable<Reemplazos> { return this.http.get<Reemplazos>(`${API}/${id}/reemplazos`); }
  /** Quien tenía el turno no acepta o no puede: le toca al siguiente. */
  descartarCandidato(id: number, idPostulacion: number, motivo: string, archivo: File | null): Observable<Reemplazos> {
    const cuerpo = conDatos({ motivo });
    if (archivo) cuerpo.append('archivo', archivo, archivo.name);
    return this.http.post<Reemplazos>(`${API}/${id}/reemplazos/${idPostulacion}/descarte`, cuerpo);
  }
  restituirCandidato(id: number, idPostulacion: number): Observable<Reemplazos> { return this.http.delete<Reemplazos>(`${API}/${id}/reemplazos/${idPostulacion}/descarte`); }
  respaldoDeDescarte(id: number, idPostulacion: number): Observable<Blob> { return pedirArchivo(this.http, `${API}/${id}/reemplazos/${idPostulacion}/descarte/respaldo`); }
  propuestaDeReemplazo(id: string | number, idPostulacion: string | number): Observable<PropuestaDeDesignacion> { return this.http.get<PropuestaDeDesignacion>(`${API}/${id}/reemplazos/${idPostulacion}`); }
  informeFinal(id: number, n: NuevoInformeFinal): Observable<Cierre> { return this.http.put<Cierre>(`${API}/${id}/informe-final`, n); }
  certificados(filtros: Record<string, string | number>): Observable<PaginaCertificados> { return this.http.get<PaginaCertificados>(`${API}/certificados`, { params: conValor(filtros) }); }
  autorizar(a: AutorizacionDeCertificados): Observable<void> { return this.http.post<void>(`${API}/certificados`, a); }
  emitir(id: number): Observable<Cierre> { return this.http.post<Cierre>(`${API}/${id}/certificado`, null); }
  certificado(id: number): Observable<Blob> { return pedirArchivo(this.http, `${API}/${id}/certificado`); }

  /** Si el servicio no responde, el menú se muestra sin ellas. */
  cargarPropias(): void { this.listar({}).subscribe({ next: (p) => this.propias.set(p.contenido), error: () => undefined }); }
}

const conDatos = (datos: object): FormData => {
  const cuerpo = new FormData();
  cuerpo.append('datos', new Blob([JSON.stringify(datos)], { type: 'application/json' }));
  return cuerpo;
};

const conArchivos = (datos: DatosActividad, archivos: File[]): FormData => {
  const cuerpo = conDatos(datos);
  archivos.forEach((a) => cuerpo.append('archivos', a, a.name));
  return cuerpo;
};

const conValor = (filtros: Record<string, string | number>): Record<string, string | number> => Object.fromEntries(Object.entries(filtros).filter(([, v]) => v !== ''));
