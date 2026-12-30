import { DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import type { EntradaHistorial } from '../api/tipos';

/** Historial de un registro, del cambio más reciente al más antiguo (RNF-003). */
@Component({
  selector: 'app-linea-tiempo',
  imports: [DatePipe],
  template: `
    @if (entradas().length) {
      <ol class="linea">
        @for (h of entradas(); track $index) {
          <li>
            <time [attr.datetime]="h.fecha">{{ conHora() ? (h.fecha | date: 'dd/MM/yyyy, HH:mm' : '-0500') : (h.fecha | date: 'dd/MM/yyyy') }}</time>
            <p class="fuerte">{{ h.operacion }}</p>
            @if (h.detalle) { <p>{{ h.detalle }}</p> }
            @if (h.autor) { <p class="texto-sec pequeno">{{ h.autor }}</p> }
          </li>
        }
      </ol>
    } @else { <p class="texto-sec">Sin registros en el historial.</p> }
  `,
  styles: `
    .linea { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; }
    li { position: relative; display: flex; flex-direction: column; gap: 1px; padding: 0 0 20px 26px; }
    li::after { content: ''; position: absolute; left: 4px; top: 8px; bottom: -8px; width: 2px; background: var(--neutro-200); }
    li:last-child { padding-bottom: 0; }
    li:last-child::after { display: none; }
    li::before { content: ''; position: absolute; left: 0; top: 6px; width: 10px; height: 10px; border-radius: 50%; background: var(--verde-800); z-index: 1; }
    time { font-size: var(--t-nota); color: var(--neutro-600); }
  `,
})
export class LineaTiempo {
  readonly entradas = input.required<EntradaHistorial[]>();
  /** Si la fecha llega sin hora, no se muestra ninguna. */
  readonly conHora = input(true);
}
