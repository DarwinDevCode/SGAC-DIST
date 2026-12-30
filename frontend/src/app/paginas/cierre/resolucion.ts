import { Component, input, model } from '@angular/core';
import { FormsModule } from '@angular/forms';
import type { ResolucionPorRegistrar } from '../../api/tipos';
import { Campo } from '../../ui/campo';

export const SIN_RESOLUCION: ResolucionPorRegistrar = { organo: '', numero: '', fecha: null };
/** Lo que se envía: nada, si no se escribió ningún dato. */
export const oNada = (r: ResolucionPorRegistrar): ResolucionPorRegistrar | null => (r.organo.trim() || r.numero.trim() || r.fecha ? { ...r, fecha: r.fecha || null } : null);

/** Referencia de una resolución emitida fuera del sistema. */
@Component({
  selector: 'app-datos-resolucion',
  imports: [FormsModule, Campo],
  template: `
    <fieldset>
      <legend>Resolución@if (opcional()) { <span class="opcional">(opcional)</span> }</legend>
      <app-campo para="r-org" etiqueta="Órgano" [opcional]="opcional()" [error]="errores()['resolucion.organo']"><input id="r-org" maxlength="60" [ngModel]="valor().organo" (ngModelChange)="cambiar({ organo: $event })" /></app-campo>
      <div class="rejilla-2">
        <app-campo para="r-num" etiqueta="Número" [opcional]="opcional()" [error]="errores()['resolucion.numero']"><input id="r-num" maxlength="60" [ngModel]="valor().numero" (ngModelChange)="cambiar({ numero: $event })" /></app-campo>
        <app-campo para="r-fec" etiqueta="Fecha" [opcional]="opcional()" [error]="errores()['resolucion.fecha']"><input id="r-fec" type="date" [ngModel]="valor().fecha" (ngModelChange)="cambiar({ fecha: $event })" /></app-campo>
      </div>
    </fieldset>
  `,
  styles: `fieldset { border: 0; margin: 0; padding: 0; display: grid; gap: var(--e3); } legend { padding: 0; margin-bottom: var(--e2); font-weight: 600; } .opcional { margin-left: 5px; font-weight: 400; color: var(--neutro-600); }`,
})
export class DatosDeResolucion {
  readonly valor = model.required<ResolucionPorRegistrar>();
  readonly errores = input<Record<string, string>>({});
  readonly opcional = input(false);

  protected cambiar(c: Partial<ResolucionPorRegistrar>): void { this.valor.update((v) => ({ ...v, ...c })); }
}
