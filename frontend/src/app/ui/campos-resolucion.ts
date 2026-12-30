import { Component, input } from '@angular/core';
import { FormsModule } from '@angular/forms';
import type { ResolucionPorRegistrar } from '../api/tipos';
import { Campo } from './campo';

export const resolucionNueva = (): ResolucionPorRegistrar => ({ organo: 'Consejo Directivo', numero: '', fecha: null });

/** Lo que falta escribir, con los mismos textos del servidor. */
export const faltaEnResolucion = (r: ResolucionPorRegistrar): Record<string, string> => ({
  ...(!r.organo.trim() && { 'resolucion.organo': 'Escribe el órgano que la emitió.' }),
  ...(!r.numero.trim() && { 'resolucion.numero': 'Escribe el número de la resolución.' }),
  ...(!r.fecha && { 'resolucion.fecha': 'Indica la fecha de la resolución.' }),
});

/** Referencia de la resolución que respalda un acto: órgano, número y fecha. Escribe sobre el objeto que recibe. */
@Component({
  selector: 'app-campos-resolucion',
  imports: [FormsModule, Campo],
  template: `
    <app-campo para="res-org" etiqueta="Órgano" [error]="errores()['resolucion.organo']"><input id="res-org" name="organo" maxlength="60" [(ngModel)]="resolucion().organo" [ngModelOptions]="{ standalone: true }" /></app-campo>
    <app-campo para="res-num" etiqueta="Número" [error]="errores()['resolucion.numero']"><input id="res-num" name="numero" maxlength="60" [(ngModel)]="resolucion().numero" [ngModelOptions]="{ standalone: true }" /></app-campo>
    <app-campo para="res-fec" etiqueta="Fecha" [error]="errores()['resolucion.fecha']"><input id="res-fec" name="fecha" type="date" [ngModel]="resolucion().fecha" (ngModelChange)="resolucion().fecha = $event || null" [ngModelOptions]="{ standalone: true }" /></app-campo>
  `,
  styles: `:host { display: contents; }`,
})
export class CamposResolucion {
  readonly resolucion = input.required<ResolucionPorRegistrar>();
  readonly errores = input<Record<string, string>>({});
}
