import { Component, computed, input } from '@angular/core';
import { Icono } from './icono';
import { defEstado } from './estados';

/** Estado de un registro: icono y etiqueta. El color acompaña, nunca es el único indicio. */
@Component({
  selector: 'app-insignia',
  imports: [Icono],
  template: `<span [class]="'insignia tono-' + def().tono"><app-icono [nombre]="def().icono" /><span>{{ def().etiqueta }}@if (detalle()) {<span class="detalle">: {{ detalle() }}</span>}</span></span>`,
  styles: `:host { display: inline-flex; } @media (max-width: 767px) { .insignia > span:last-child { white-space: normal; } } .detalle { font-weight: 400; white-space: normal; }`,
})
export class Insignia {
  /** Clave de la tabla de estados, p. ej. «postulacion.enviada». */
  readonly clave = input.required<string>();
  /** Precisión que se lee junto al estado, p. ej. «falta el secretario». */
  readonly detalle = input<string>('');
  protected readonly def = computed(() => defEstado(this.clave()));
}
