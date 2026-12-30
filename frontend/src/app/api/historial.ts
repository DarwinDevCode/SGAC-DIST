import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import type { HistorialDeConcursos, PaginaEstudiantes } from './tipos';

const API = '/api/v1/historial';

/** Postulaciones y resultados de los estudiantes (CU-47). Lo ocurrido en sus ayudantías se pide aparte, a su servicio. */
@Injectable({ providedIn: 'root' })
export class ApiHistorial {
  private readonly http = inject(HttpClient);

  buscar(texto: string, pagina: number): Observable<PaginaEstudiantes> { return this.http.get<PaginaEstudiantes>(API, { params: { texto, pagina, tamano: 20 } }); }
  deConcursos(id: string | number): Observable<HistorialDeConcursos> { return this.http.get<HistorialDeConcursos>(`${API}/${id}`); }
}
