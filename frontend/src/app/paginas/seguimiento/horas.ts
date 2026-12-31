import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, effect, inject, input, untracked } from '@angular/core';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta } from '../../api/consulta';
import { Espera } from '../../ui/espera';

/** Horas de la ayudantía por semana y acumuladas (CU-37; RF-031). */
@Component({
  selector: 'app-horas',
  imports: [DatePipe, DecimalPipe, Espera],
  template: `
    @if (consulta.datos(); as d) {
      @if (d.semanas.length) {
        <section class="hoja">
          <div class="tabla-contenedor" tabindex="0" role="region" aria-label="Horas por semana">
            <table class="tabla">
              <caption class="sr-only">Horas por semana</caption>
              <thead><tr><th scope="col">Semana del</th><th scope="col" class="num">Planificadas</th><th scope="col" class="num">Registradas</th><th scope="col" class="num">Validadas</th></tr></thead>
              <tbody>
                @for (s of d.semanas; track s.semana) {
                  <tr><th scope="row">{{ s.semana | date: 'dd/MM/yyyy' }}</th><td class="num">{{ s.planificadas | number: '1.0-2' }}</td><td class="num">{{ s.registradas | number: '1.0-2' }}</td><td class="num">{{ s.aprobadas | number: '1.0-2' }}</td></tr>
                }
              </tbody>
              <tfoot><tr><th scope="row">Total</th><td class="num">{{ d.planificadas | number: '1.0-2' }}</td><td class="num">{{ d.registradas | number: '1.0-2' }}</td><td class="num">{{ d.aprobadas | number: '1.0-2' }}</td></tr></tfoot>
            </table>
          </div>
        </section>
      } @else { <div class="vacio"><p>Aún no hay horas planificadas ni registradas.</p></div> }
    } @else { <app-espera [consulta]="consulta" /> }
  `,
})
export class Horas {
  readonly ayudantia = input.required<number>();
  private readonly api = inject(ApiAyudantias);
  protected readonly consulta = new Consulta(() => this.api.avance(this.ayudantia()));

  constructor() { effect(() => { this.ayudantia(); untracked(() => this.consulta.cargar()); }); }
}
