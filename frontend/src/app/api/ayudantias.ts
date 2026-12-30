import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable } from 'rxjs';
import type { Ayudantia, CambioDeDocente, Designacion, PaginaAyudantias, PaginaPorDesignar, PropuestaDeDesignacion, ResumenAyudantia } from './tipos';

const API = '/api/v1/ayudantias';

/** Designación de ayudantes y sus ayudantías (CU-31 y CU-33). */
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
  obtener(id: string | number): Observable<Ayudantia> { return this.http.get<Ayudantia>(`${API}/${id}`); }
  cambiarDocente(id: number, d: CambioDeDocente): Observable<Ayudantia> { return this.http.post<Ayudantia>(`${API}/${id}/docentes`, d); }

  /** Si el servicio no responde, el menú se muestra sin ellas. */
  cargarPropias(): void { this.listar({}).subscribe({ next: (p) => this.propias.set(p.contenido), error: () => undefined }); }
}

const conValor = (filtros: Record<string, string | number>): Record<string, string | number> => Object.fromEntries(Object.entries(filtros).filter(([, v]) => v !== ''));
