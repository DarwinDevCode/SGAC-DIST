import { Component, input } from '@angular/core';
import { Icono } from './icono';

/** Pasos de un formulario por partes. El actual se distingue por su marca y por aria-current, no solo por el color. */
@Component({
  selector: 'app-pasos',
  imports: [Icono],
  template: `
    <ol>
      @for (p of pasos(); track p; let i = $index) {
        <li [class.hecho]="i < actual()" [class.actual]="i === actual()" [attr.aria-current]="i === actual() ? 'step' : null">
          <span class="numero">@if (i < actual()) { <app-icono nombre="check" [tamano]="14" /> } @else { {{ i + 1 }} }</span>
          <span class="texto">{{ p }}</span>
        </li>
      }
    </ol>
  `,
  styles: `
    ol { list-style: none; margin: 0; padding: 0 var(--hoja); display: flex; gap: var(--e6); border-bottom: var(--borde); }
    li { display: flex; align-items: center; gap: 10px; color: var(--neutro-600); flex: 1; min-width: 0; padding: 14px 0 12px; border-bottom: 3px solid transparent; margin-bottom: -1px; font-weight: 600; font-size: var(--t-dato); }
    .numero { width: 24px; height: 24px; border-radius: 50%; display: inline-flex; align-items: center; justify-content: center; border: 1px solid var(--neutro-400); font-size: var(--t-nota); flex: none; }
    .actual { color: var(--verde-800); border-bottom-color: var(--verde-600); }
    .actual .numero { border-color: var(--verde-800); background: var(--verde-800); color: var(--neutro-0); }
    .hecho .numero { border-color: var(--verde-800); color: var(--verde-800); }
    @media (max-width: 767px) { li { flex: 0 1 auto; } li.actual { flex: 1; } li:not(.actual) .texto { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); } }
  `,
})
export class Pasos {
  readonly pasos = input.required<string[]>();
  readonly actual = input.required<number>();
}
