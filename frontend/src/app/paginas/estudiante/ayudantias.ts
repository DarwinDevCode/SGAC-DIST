import { DecimalPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta } from '../../api/consulta';
import { Espera } from '../../ui/espera';
import { Insignia } from '../../ui/insignia';
import { Paginacion } from '../../ui/paginacion';

/** Ayudantías del estudiante (RF-027). */
@Component({
  selector: 'app-mis-ayudantias',
  imports: [RouterLink, DecimalPipe, Insignia, Espera, Paginacion],
  template: `
    <div class="encabezado-vista"><div><h1>Mis ayudantías</h1></div></div>
    @if (consulta.datos(); as d) {
      @if (d.total) {
        <div class="hoja">
          <ul class="lista" [attr.aria-busy]="consulta.cargando()">
            @for (a of d.contenido; track a.id) {
              <li>
                <div class="crece">
                  <h2><a [routerLink]="['/estudiante/ayudantias', a.id]">{{ a.asignatura }}</a></h2>
                  <p class="texto-sec">{{ a.periodo }} · {{ a.horasSemanales | number: '1.0-1' }} horas por semana</p>
                  <p class="texto-sec pequeno">{{ a.docente }}</p>
                </div>
                <app-insignia [clave]="'ayudantia.' + a.estado" />
              </li>
            }
          </ul>
          <app-paginacion [de]="d" (ir)="ir($event)" />
        </div>
      } @else { <div class="vacio"><p>No tienes ayudantías.</p></div> }
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .lista > li { align-items: flex-start; padding-block: var(--e4); }
  `,
})
export class MisAyudantias {
  private readonly api = inject(ApiAyudantias);
  private readonly pagina = signal(0);
  protected readonly consulta = new Consulta(() => this.api.listar({ pagina: this.pagina() }));

  constructor() { this.consulta.cargar(); }

  protected ir(pagina: number): void {
    this.pagina.set(pagina);
    this.consulta.cargar();
  }
}
