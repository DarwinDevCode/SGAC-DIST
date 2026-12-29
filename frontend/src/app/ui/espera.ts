import { Component, input } from '@angular/core';
import type { Consulta } from '../api/consulta';
import { Icono } from './icono';

/** Lo que se muestra mientras no hay datos: la carga o el error con la opción de repetir. */
@Component({
  selector: 'app-espera',
  imports: [Icono],
  template: `
    @if (consulta().error()) {
      <div class="franja tono-error" role="alert"><app-icono nombre="circle-x" />
        <div><p>{{ consulta().error() }}</p><button type="button" class="btn btn-secundario btn-pequeno" (click)="consulta().cargar()">Reintentar</button></div></div>
    } @else { <p class="cargando" role="status">Cargando…</p> }
  `,
  styles: `
    :host { display: block; padding: 20px var(--hoja); }
    .franja button { margin-top: 10px; }
    .cargando { color: var(--neutro-600); }
    @media (prefers-reduced-motion: no-preference) { .cargando { animation: aparecer .2s .25s both; } }
    @keyframes aparecer { from { opacity: 0; } }
  `,
})
export class Espera {
  readonly consulta = input.required<Consulta<unknown>>();
}

/** Error general de un formulario; recibe el foco para que se lea al aparecer. */
@Component({
  selector: 'app-error-envio',
  imports: [Icono],
  template: `@if (error()) { <div class="franja tono-error error-envio" role="alert" tabindex="-1"><app-icono nombre="circle-x" /><p>{{ error() }}</p></div> }`,
  // Sin error no ocupa lugar entre los campos
  styles: `:host:empty { display: none; }`,
})
export class ErrorEnvio {
  readonly error = input.required<string>();
}
