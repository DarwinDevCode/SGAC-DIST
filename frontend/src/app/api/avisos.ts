import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, Subscription, tap } from 'rxjs';
import type { PaginaAvisos } from './tipos';

const API = '/api/v1/avisos';

/** Avisos de quien ingresó (CU-02). Guarda cuántos hay sin leer para mostrarlo en la cabecera. */
@Injectable({ providedIn: 'root' })
export class ApiAvisos {
  private readonly http = inject(HttpClient);
  readonly sinLeer = signal(0);
  private pendiente?: Subscription;

  listar(soloSinLeer: boolean, pagina: number): Observable<PaginaAvisos> { return this.http.get<PaginaAvisos>(API, { params: { soloSinLeer, pagina } }); }
  /** Una consulta nueva descarta la anterior, que pudo salir antes de marcar una lectura. Si falla, se conserva el número. */
  contar(): void {
    this.pendiente?.unsubscribe();
    this.pendiente = this.http.get<{ cantidad: number }>(`${API}/sin-leer`).subscribe({ next: (r) => this.sinLeer.set(r.cantidad), error: () => undefined });
  }
  leer(id: number): Observable<void> { return this.http.put<void>(`${API}/${id}/lectura`, null).pipe(tap(() => this.contar())); }
  /** Marca los que la persona ya vio; uno que llegue mientras tanto sigue sin leer. */
  leerTodos(hasta: number): Observable<void> { return this.http.put<void>(`${API}/lectura`, null, { params: { hasta } }).pipe(tap(() => this.contar())); }
}
