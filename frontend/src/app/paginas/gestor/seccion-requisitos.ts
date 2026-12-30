import { Component, input } from '@angular/core';
import { FormsModule } from '@angular/forms';
import type { Envio } from '../../api/consulta';
import type { ContenidoDelReglamento } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Icono } from '../../ui/icono';
import { quitarRequisito, renombrarRequisito } from './contenido';

type Documento = ContenidoDelReglamento['documentos'][number];

/** Requisitos del postulante y documentos con los que se comprueban (RF-051). */
@Component({
  selector: 'app-seccion-requisitos',
  imports: [FormsModule, Campo, Icono],
  template: `
    @let c = contenido(); @let e = envio().campos();
    <h2>Requisitos</h2>
    @for (r of c.requisitos; track r; let i = $index) {
      <div class="entrada" role="group" [attr.aria-label]="'Requisito ' + r.literal">
        <div class="corta">
          <app-campo [para]="'q-l' + i" etiqueta="Literal" [error]="e['requisitos[' + i + '].literal']"><input [id]="'q-l' + i" maxlength="5" [ngModel]="r.literal" (ngModelChange)="renombrar(i, $event)" /></app-campo>
          <app-campo [para]="'q-a' + i" etiqueta="Artículo" [error]="e['requisitos[' + i + '].articulo']"><input [id]="'q-a' + i" maxlength="30" [(ngModel)]="r.articulo" /></app-campo>
          <app-campo [para]="'q-r' + i" etiqueta="Lo verifica" [opcional]="true"><select [id]="'q-r' + i" [(ngModel)]="r.responsable"><option [ngValue]="null">Sin definir</option><option value="COORDINADOR">Coordinador</option><option value="DOCENTE">Docente responsable</option></select></app-campo>
        </div>
        <app-campo [para]="'q-d' + i" etiqueta="Descripción" [error]="e['requisitos[' + i + '].descripcion']"><textarea [id]="'q-d' + i" rows="2" maxlength="400" [(ngModel)]="r.descripcion"></textarea></app-campo>
        <div class="fila-entre">
          <div class="fila"><label class="opcion"><input type="checkbox" [(ngModel)]="r.obligatorio" />Obligatorio</label><label class="opcion"><input type="checkbox" [(ngModel)]="r.soloPracticaLaboral" />Solo para prácticas laborales</label></div>
          @if (editable()) { <button type="button" class="btn btn-texto btn-pequeno" (click)="quitar(i)" [attr.aria-label]="'Quitar el requisito ' + r.literal"><app-icono nombre="trash-2" />Quitar</button> }
        </div>
      </div>
    } @empty { <p class="texto-sec">Sin requisitos.</p> }
    @if (editable()) { <button type="button" class="btn btn-secundario agregar" (click)="agregarRequisito()"><app-icono nombre="plus" />Agregar requisito</button> }
    <h2>Documentos</h2>
    @for (d of c.documentos; track d; let i = $index) {
      <div class="entrada" role="group" [attr.aria-label]="'Documento ' + d.nombre">
        <div class="ancha">
          <app-campo [para]="'d-n' + i" etiqueta="Nombre" [error]="e['documentos[' + i + '].nombre']"><input [id]="'d-n' + i" maxlength="120" [(ngModel)]="d.nombre" /></app-campo>
          <app-campo [para]="'d-t' + i" etiqueta="Tamaño máximo (MB)" [error]="e['documentos[' + i + '].tamanoMaximoKb']"><input [id]="'d-t' + i" type="number" min="0.1" step="0.1" [ngModel]="d.tamanoMaximoKb ? redondeado(d.tamanoMaximoKb / 1024) : null" (ngModelChange)="tamano(d, $event)" [ngModelOptions]="{ updateOn: 'blur' }" /></app-campo>
        </div>
        <div class="fila" role="group" aria-label="Formatos"><span class="rotulo">Formatos</span>
          @for (f of formatos; track f) { <label class="opcion"><input type="checkbox" [checked]="d.formatos.includes(f)" (change)="alternarFormato(d, f)" />{{ f }}</label> }</div>
        <div class="fila" role="group" aria-label="Requisitos que respalda"><span class="rotulo">Respalda</span>
          @for (r of c.requisitos; track r) { @if (r.literal) { <label class="opcion"><input type="checkbox" [checked]="d.respalda.includes(r.literal)" (change)="alternarRespaldo(d, r.literal)" [attr.aria-label]="'Requisito ' + r.literal" />{{ r.literal }})</label> } }</div>
        @if (e['documentos[' + i + '].respalda']; as m) { <p class="error-campo">{{ m }}</p> }
        <div class="fila-entre">
          <label class="opcion"><input type="checkbox" [(ngModel)]="d.obligatorio" />Obligatorio</label>
          @if (editable()) { <button type="button" class="btn btn-texto btn-pequeno" (click)="quitarDocumento(i)" [attr.aria-label]="'Quitar ' + d.nombre"><app-icono nombre="trash-2" />Quitar</button> }
        </div>
      </div>
    } @empty { <p class="texto-sec">Sin documentos.</p> }
    @if (editable()) { <button type="button" class="btn btn-secundario agregar" (click)="agregarDocumento()"><app-icono nombre="plus" />Agregar documento</button> }
  `,
  styles: `
    .corta { display: grid; grid-template-columns: 90px 1fr 1fr; gap: var(--e4); } .ancha { display: grid; grid-template-columns: 1fr 180px; gap: var(--e4); }
    .rotulo { font-size: var(--t-dato); font-weight: 600; min-width: 72px; }
    @media (max-width: 600px) { .corta, .ancha { grid-template-columns: minmax(0, 1fr); } }
  `,
  host: { class: 'seccion-reglamento' },
})
export class SeccionRequisitos {
  readonly contenido = input.required<ContenidoDelReglamento>();
  readonly envio = input.required<Envio>();
  readonly editable = input(false);
  protected readonly formatos: Documento['formatos'] = ['PDF', 'JPG', 'PNG'];

  protected renombrar(i: number, literal: string): void { renombrarRequisito(this.contenido(), i, literal); }
  protected quitar(i: number): void { quitarRequisito(this.contenido(), i); this.envio().limpiar(); }
  protected agregarRequisito(): void { this.contenido().requisitos.push({ literal: '', descripcion: '', articulo: '', obligatorio: true, soloPracticaLaboral: false, responsable: null }); }
  protected quitarDocumento(i: number): void { this.contenido().documentos.splice(i, 1); this.envio().limpiar(); }
  protected agregarDocumento(): void { this.contenido().documentos.push({ nombre: '', obligatorio: true, tamanoMaximoKb: 5120, formatos: ['PDF'], respalda: [] }); }
  protected redondeado(mb: number): number { return Math.round(mb * 100) / 100; }
  protected tamano(d: Documento, mb: number | null): void { d.tamanoMaximoKb = Math.round((mb ?? 0) * 1024); }
  protected alternarFormato(d: Documento, f: Documento['formatos'][number]): void { d.formatos = d.formatos.includes(f) ? d.formatos.filter((x) => x !== f) : [...d.formatos, f]; }
  protected alternarRespaldo(d: Documento, literal: string): void { d.respalda = d.respalda.includes(literal) ? d.respalda.filter((x) => x !== literal) : [...d.respalda, literal]; }
}
