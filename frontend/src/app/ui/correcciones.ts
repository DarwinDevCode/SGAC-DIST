import { DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import type { CorreccionRegistrada } from '../api/tipos';

/** Correcciones de lo que ya estaba cerrado, con lo que había antes (RF-061, RN-27). */
@Component({
  selector: 'app-correcciones',
  imports: [DatePipe],
  template: `
    @if (correcciones().length) {
      <section class="hoja" aria-labelledby="t-cor"><div class="hoja-cab"><h2 id="t-cor">Correcciones</h2></div>
        <ul class="lista">
          @for (x of correcciones(); track $index) {
            <li><div class="crece"><p class="fuerte">{{ x.detalle }}</p><p>Antes: {{ x.valorAnterior }}</p><p>Ahora: {{ x.valorNuevo }}</p>
              <p class="texto-sec pequeno">{{ x.motivo }}</p>
              <p class="texto-sec pequeno">{{ x.autor }}, {{ x.corregidaEn | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}@if (x.resolucion) { · {{ x.resolucion }} }</p></div></li>
          }
        </ul></section>
    }
  `,
  styles: `:host { display: contents; }`,
})
export class Correcciones {
  readonly correcciones = input.required<CorreccionRegistrada[]>();
}
