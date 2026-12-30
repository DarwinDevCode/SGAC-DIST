import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, effect, inject, input, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta } from '../../api/consulta';
import { Espera } from '../../ui/espera';
import { Insignia } from '../../ui/insignia';

/** Períodos de los que se presenta un informe de labores, con su estado (CU-38; RF-032). */
@Component({
  selector: 'app-periodos-de-informe',
  imports: [RouterLink, DatePipe, DecimalPipe, Espera, Insignia],
  template: `
    @if (consulta.datos(); as d) {
      @if (d.periodos.length) {
        <section class="hoja" aria-label="Informes de labores">
          <ul class="lista">
            @for (p of d.periodos; track p.desde) {
              <li>
                <div class="crece">
                  <h2>Del {{ p.desde | date: 'dd/MM/yyyy' }} al {{ p.hasta | date: 'dd/MM/yyyy' }}</h2>
                  <p class="texto-sec">{{ p.horas | number: '1.0-2' }} horas validadas en {{ p.aprobadas }} {{ p.aprobadas === 1 ? 'actividad' : 'actividades' }}</p>
                </div>
                @if (p.idInforme) {
                  <app-insignia [clave]="'informe.' + p.estado" />
                  <a class="btn btn-secundario btn-pequeno" [routerLink]="[ruta(), ayudantia(), 'informes', p.idInforme]" [attr.aria-label]="'Ver el informe del ' + (p.desde | date: 'dd/MM/yyyy')">Ver informe</a>
                } @else if (!p.terminado) { <span class="texto-sec pequeno">En curso</span> }
                @else if (propia() && d.activa) { <a class="btn btn-primario btn-pequeno" [routerLink]="[ruta(), ayudantia(), 'informes', 'nuevo']" [queryParams]="{ desde: p.desde }">Escribir informe</a> }
                @else { <span class="texto-sec pequeno">Sin informe</span> }
              </li>
            }
          </ul>
        </section>
      } @else { <div class="vacio"><p>El primer informe se podrá escribir cuando termine el primer período de la ayudantía.</p></div> }
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `@media (max-width: 600px) { .lista > li { flex-wrap: wrap; } .crece { flex-basis: 100%; } }`,
})
export class PeriodosDeInformes {
  readonly ayudantia = input.required<number>();
  readonly ruta = input.required<string>();
  readonly propia = input(false);
  private readonly api = inject(ApiAyudantias);
  protected readonly consulta = new Consulta(() => this.api.periodosDeInforme(this.ayudantia()));

  constructor() { effect(() => { this.ayudantia(); untracked(() => this.consulta.cargar()); }); }
}
