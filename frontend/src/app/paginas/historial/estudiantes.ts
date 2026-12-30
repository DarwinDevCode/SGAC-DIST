import { Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Consulta } from '../../api/consulta';
import { ApiHistorial } from '../../api/historial';
import { Espera } from '../../ui/espera';
import { Paginacion } from '../../ui/paginacion';

/** Estudiantes que han postulado, para abrir su historial (CU-47; RF-042). */
@Component({
  selector: 'app-estudiantes-con-historial',
  imports: [FormsModule, RouterLink, Espera, Paginacion],
  template: `
    <div class="encabezado-vista"><div><h1>Historial</h1></div></div>
    <div class="hoja">
      <div class="filtros" role="group" aria-label="Filtros"><div class="campo"><label for="h-b">Nombre o correo</label><input id="h-b" type="search" [ngModel]="texto()" (ngModelChange)="escribir($event)" /></div></div>
      @if (consulta.datos(); as d) {
        @if (d.total) {
          <div class="tabla-contenedor" [attr.aria-busy]="consulta.cargando()"><table class="tabla tabla-tarjetas"><caption class="sr-only">Estudiantes</caption>
            <thead><tr><th scope="col">Estudiante</th><th scope="col">Correo</th><th scope="col" class="num">Postulaciones</th></tr></thead>
            <tbody>
              @for (e of d.contenido; track e.id) {
                <tr><th scope="row"><a [routerLink]="[ruta, e.id]">{{ e.nombre }}</a></th><td data-etiqueta="Correo" class="correo">{{ e.correo }}</td><td data-etiqueta="Postulaciones" class="num">{{ e.postulaciones }}</td></tr>
              }
            </tbody>
          </table></div>
          <app-paginacion [de]="d" (ir)="ir($event)" />
        } @else { <div class="vacio"><p>{{ filtro().texto ? 'Ningún estudiante coincide con la búsqueda.' : 'Aún no hay postulaciones.' }}</p></div> }
      } @else { <app-espera [consulta]="consulta" /> }
    </div>
  `,
  styles: `.filtros .campo { flex: 1 1 280px; max-width: 380px; } .correo { overflow-wrap: anywhere; }`,
})
export class EstudiantesConHistorial {
  private readonly api = inject(ApiHistorial);
  protected readonly ruta = `/${inject(Router).url.split('/')[1]}/historial`;
  protected readonly texto = signal('');
  protected readonly filtro = signal({ texto: '', pagina: 0 });
  protected readonly consulta = new Consulta(() => this.api.buscar(this.filtro().texto, this.filtro().pagina));
  private espera?: ReturnType<typeof setTimeout>;

  constructor() { effect(() => { this.filtro(); untracked(() => this.consulta.cargar()); }); }

  /** Busca cuando se deja de escribir, no con cada letra. */
  protected escribir(texto: string): void {
    this.texto.set(texto);
    clearTimeout(this.espera);
    this.espera = setTimeout(() => this.filtro.set({ texto: texto.trim(), pagina: 0 }), 300);
  }
  protected ir(pagina: number): void { this.filtro.update((f) => ({ ...f, pagina })); }
}
