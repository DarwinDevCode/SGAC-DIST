import { Component, input } from '@angular/core';
import { FormsModule } from '@angular/forms';
import type { Envio } from '../../api/consulta';
import type { ContenidoDelReglamento } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Icono } from '../../ui/icono';

/** Cargos de la comisión, modalidades con sus horas y causales de terminación (RF-056). */
@Component({
  selector: 'app-seccion-ayudantia',
  imports: [FormsModule, Campo, Icono],
  template: `
    @let c = contenido(); @let e = envio().campos();
    <h2>Comisión de selección</h2>
    @for (g of c.cargos; track g; let i = $index) {
      <div class="entrada" role="group" [attr.aria-label]="'Cargo ' + g.nombre">
        <div class="cargo">
          <app-campo [para]="'c-n' + i" etiqueta="Cargo" [error]="e['cargos[' + i + '].nombre']"><input [id]="'c-n' + i" maxlength="40" [(ngModel)]="g.nombre" /></app-campo>
          <app-campo [para]="'c-d' + i" etiqueta="Quién lo ocupa" [error]="e['cargos[' + i + '].descripcion']"><input [id]="'c-d' + i" maxlength="200" [(ngModel)]="g.descripcion" /></app-campo>
          <app-campo [para]="'c-c' + i" etiqueta="Integrantes" [error]="e['cargos[' + i + '].cantidad']"><input [id]="'c-c' + i" type="number" min="1" [(ngModel)]="g.cantidad" /></app-campo>
        </div>
        @if (editable()) { <button type="button" class="btn btn-texto btn-pequeno agregar" (click)="quitar(c.cargos, i)" [attr.aria-label]="'Quitar ' + g.nombre"><app-icono nombre="trash-2" />Quitar</button> }
      </div>
    } @empty { <p class="texto-sec">Sin cargos.</p> }
    @if (editable()) { <button type="button" class="btn btn-secundario agregar" (click)="c.cargos.push({ nombre: '', descripcion: '', cantidad: 1 })"><app-icono nombre="plus" />Agregar cargo</button> }
    <h2>Modalidades</h2>
    @for (m of c.modalidades; track m; let i = $index) {
      <div class="entrada" role="group" [attr.aria-label]="'Modalidad ' + m.nombre">
        <div class="rejilla-3">
          <app-campo [para]="'m-n' + i" etiqueta="Modalidad" [error]="e['modalidades[' + i + '].nombre']"><input [id]="'m-n' + i" maxlength="60" [(ngModel)]="m.nombre" /></app-campo>
          <app-campo [para]="'m-i' + i" etiqueta="Horas semanales, mínimo" [error]="e['modalidades[' + i + '].horasMin']"><input [id]="'m-i' + i" type="number" min="0" step="0.1" [(ngModel)]="m.horasMin" /></app-campo>
          <app-campo [para]="'m-a' + i" etiqueta="Horas semanales, máximo" [error]="e['modalidades[' + i + '].horasMax']"><input [id]="'m-a' + i" type="number" min="0" step="0.1" [(ngModel)]="m.horasMax" /></app-campo>
        </div>
        <div class="fila-entre"><label class="opcion"><input type="checkbox" [(ngModel)]="m.practicaLaboral" />Vale como práctica laboral</label>
          @if (editable()) { <button type="button" class="btn btn-texto btn-pequeno" (click)="quitar(c.modalidades, i)" [attr.aria-label]="'Quitar ' + m.nombre"><app-icono nombre="trash-2" />Quitar</button> }</div>
      </div>
    } @empty { <p class="texto-sec">Sin modalidades.</p> }
    @if (editable()) { <button type="button" class="btn btn-secundario agregar" (click)="c.modalidades.push({ nombre: '', horasMin: null!, horasMax: null!, practicaLaboral: false })"><app-icono nombre="plus" />Agregar modalidad</button> }
    <h2>Causales de terminación</h2>
    @for (k of c.causales; track k; let i = $index) {
      <div class="entrada" role="group" [attr.aria-label]="'Causal ' + (i + 1)">
        <div class="causal">
          <app-campo [para]="'x-t' + i" etiqueta="Tipo" [error]="e['causales[' + i + '].tipo']"><select [id]="'x-t' + i" [(ngModel)]="k.tipo"><option value="PERDIDA">Pérdida</option><option value="FINALIZACION">Finalización</option></select></app-campo>
          <app-campo [para]="'x-d' + i" etiqueta="Causal" [error]="e['causales[' + i + '].descripcion']"><input [id]="'x-d' + i" maxlength="200" [(ngModel)]="k.descripcion" /></app-campo>
          <app-campo [para]="'x-a' + i" etiqueta="Artículo" [opcional]="true" [error]="e['causales[' + i + '].articulo']"><input [id]="'x-a' + i" maxlength="30" placeholder="Sin definir" [(ngModel)]="k.articulo" /></app-campo>
        </div>
        @if (editable()) { <button type="button" class="btn btn-texto btn-pequeno agregar" (click)="quitar(c.causales, i)" [attr.aria-label]="'Quitar la causal ' + (i + 1)"><app-icono nombre="trash-2" />Quitar</button> }
      </div>
    } @empty { <p class="texto-sec">Sin causales.</p> }
    @if (editable()) { <button type="button" class="btn btn-secundario agregar" (click)="c.causales.push({ tipo: 'PERDIDA', descripcion: '', articulo: null })"><app-icono nombre="plus" />Agregar causal</button> }
  `,
  styles: `
    .cargo { display: grid; grid-template-columns: 1fr 2fr 110px; gap: var(--e4); } .causal { display: grid; grid-template-columns: 150px 1fr 150px; gap: var(--e4); }
    @media (max-width: 767px) { .cargo, .causal { grid-template-columns: minmax(0, 1fr); } }
  `,
  host: { class: 'seccion-reglamento' },
})
export class SeccionAyudantia {
  readonly contenido = input.required<ContenidoDelReglamento>();
  readonly envio = input.required<Envio>();
  readonly editable = input(false);

  protected quitar(lista: unknown[], i: number): void { lista.splice(i, 1); this.envio().limpiar(); }
}
