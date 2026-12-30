import { Component, input } from '@angular/core';
import { FormsModule } from '@angular/forms';
import type { Envio } from '../../api/consulta';
import type { ContenidoDelReglamento, RubroDelReglamento } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Icono } from '../../ui/icono';
import { quitarComponente, renombrarComponente } from './contenido';

/** Componentes, rubros con su forma de cálculo y criterios de desempate (RF-052, RF-055). */
@Component({
  selector: 'app-seccion-calificacion',
  imports: [FormsModule, Campo, Icono],
  template: `
    @let c = contenido(); @let e = envio().campos();
    <h2>Componentes</h2>
    @for (k of c.componentes; track k; let i = $index) {
      @let f = 'componentes[' + i + '].';
      <div class="entrada" role="group" [attr.aria-label]="'Componente ' + k.nombre">
        <div class="rejilla-3">
          <app-campo [para]="'k-n' + i" etiqueta="Componente" [error]="e[f + 'nombre']"><input [id]="'k-n' + i" maxlength="60" [ngModel]="k.nombre" (ngModelChange)="renombrar(i, $event)" /></app-campo>
          <app-campo [para]="'k-p' + i" etiqueta="Puntaje máximo" [error]="e[f + 'puntajeMaximo']"><input [id]="'k-p' + i" type="number" min="0" step="0.01" [(ngModel)]="k.puntajeMaximo" /></app-campo>
          <app-campo [para]="'k-m' + i" etiqueta="Califica" [error]="e[f + 'modo']"><select [id]="'k-m' + i" [(ngModel)]="k.modo"><option value="UNICA">La comisión, una vez</option><option value="PROMEDIO">Cada integrante, y se promedia</option></select></app-campo>
        </div>
        @for (r of k.rubros; track r; let j = $index) {
          @let g = f + 'rubros[' + j + '].'; @let u = i + '-' + j;
          <div class="rubro" role="group" [attr.aria-label]="'Rubro ' + r.literal">
            <div class="linea">
              <app-campo [para]="'r-l' + u" etiqueta="Literal" [error]="e[g + 'literal']"><input [id]="'r-l' + u" maxlength="5" [(ngModel)]="r.literal" /></app-campo>
              <app-campo [para]="'r-n' + u" etiqueta="Rubro" [error]="e[g + 'nombre']"><input [id]="'r-n' + u" maxlength="200" [(ngModel)]="r.nombre" /></app-campo>
              <app-campo [para]="'r-p' + u" etiqueta="Máximo" [error]="e[g + 'puntajeMaximo']"><input [id]="'r-p' + u" type="number" min="0" step="0.01" [(ngModel)]="r.puntajeMaximo" /></app-campo>
            </div>
            <div class="rejilla-3">
              <app-campo [para]="'r-c' + u" etiqueta="Cálculo" [error]="e[g + 'calculo']"><select [id]="'r-c' + u" [ngModel]="r.calculo" (ngModelChange)="calculo(r, $event)">
                <option value="DIRECTO">Puntaje directo</option><option value="RANGO">Según el rango de la nota</option><option value="RANGO_ACUMULADO">Suma de varias notas por rango</option><option value="POR_UNIDAD">Puntos por cada uno</option></select></app-campo>
              @if (r.calculo === 'POR_UNIDAD') { <app-campo [para]="'r-u' + u" etiqueta="Puntos por cada uno" [error]="e[g + 'puntosPorUnidad']"><input [id]="'r-u' + u" type="number" min="0" step="0.01" [(ngModel)]="r.puntosPorUnidad" /></app-campo> }
              <app-campo [para]="'r-v' + u" etiqueta="Antigüedad máxima (meses)" [opcional]="true" [error]="e[g + 'ventanaMeses']"><input [id]="'r-v' + u" type="number" placeholder="Sin límite" min="1" [(ngModel)]="r.ventanaMeses" /></app-campo>
            </div>
            @if (r.calculo === 'RANGO' || r.calculo === 'RANGO_ACUMULADO') {
              <div class="tabla-contenedor"><table class="tabla rangos"><caption class="sr-only">Rangos del rubro {{ r.literal }}</caption>
                <thead><tr><th scope="col">Nota desde</th><th scope="col">Hasta</th><th scope="col">Puntos</th>@if (editable()) { <th scope="col"><span class="sr-only">Quitar</span></th> }</tr></thead>
                <tbody>@for (x of r.rangos; track x; let n = $index) {
                  <tr>@for (p of partes; track p.clave) { @let m = e[g + 'rangos[' + n + '].' + p.clave];
                      <td><input class="celda" type="number" min="0" step="0.01" [(ngModel)]="x[p.clave]" [attr.aria-label]="p.texto + ', rango ' + (n + 1)" [attr.aria-invalid]="!!m" />@if (m) { <span class="error-campo">{{ m }}</span> }</td> }
                    @if (editable()) { <td class="acciones"><button type="button" class="btn btn-texto btn-pequeno" (click)="quitarDe(r.rangos, n)" [attr.aria-label]="'Quitar el rango ' + (n + 1)"><app-icono nombre="trash-2" /></button></td> }</tr>
                }</tbody></table></div>
              @if (editable()) { <button type="button" class="btn btn-texto btn-pequeno agregar" (click)="agregarRango(r)"><app-icono nombre="plus" />Agregar rango</button> }
            }
            @if (editable()) { <button type="button" class="btn btn-texto btn-pequeno quitar" (click)="quitarDe(k.rubros, j)" [attr.aria-label]="'Quitar el rubro ' + r.literal"><app-icono nombre="trash-2" />Quitar rubro</button> }
          </div>
        }
        @if (editable()) {
          <div class="fila-entre"><button type="button" class="btn btn-secundario btn-pequeno" (click)="agregarRubro(k.rubros)"><app-icono nombre="plus" />Agregar rubro</button>
            <button type="button" class="btn btn-texto btn-pequeno" (click)="quitar(i)" [attr.aria-label]="'Quitar ' + k.nombre"><app-icono nombre="trash-2" />Quitar componente</button></div>
        }
      </div>
    } @empty { <p class="texto-sec">Sin componentes.</p> }
    @if (editable()) { <button type="button" class="btn btn-secundario agregar" (click)="agregarComponente()"><app-icono nombre="plus" />Agregar componente</button> }
    <h2>Desempate</h2>
    <p class="texto-sec">Se aplican en este orden.</p>
    @for (d of c.desempate; track d; let i = $index) {
      <div class="entrada" role="group" [attr.aria-label]="'Criterio ' + (i + 1)">
        <div class="rejilla-2">
          <app-campo [para]="'t-d' + i" [etiqueta]="'Criterio ' + (i + 1)" [error]="e['desempate[' + i + '].descripcion']"><input [id]="'t-d' + i" maxlength="200" [(ngModel)]="d.descripcion" /></app-campo>
          <app-campo [para]="'t-c' + i" etiqueta="Decide" [error]="e['desempate[' + i + '].componente']"><select [id]="'t-c' + i" [(ngModel)]="d.componente"><option [ngValue]="null">La comisión</option>@for (k of c.componentes; track k) { @if (k.nombre) { <option [ngValue]="k.nombre">El puntaje de {{ k.nombre }}</option> } }</select></app-campo>
        </div>
        @if (editable()) {
          <div class="fila">@if (i) { <button type="button" class="btn btn-texto btn-pequeno" (click)="subir(i)" [attr.aria-label]="'Subir el criterio ' + (i + 1)">Subir</button> }
            <button type="button" class="btn btn-texto btn-pequeno" (click)="quitarDe(c.desempate, i)" [attr.aria-label]="'Quitar el criterio ' + (i + 1)"><app-icono nombre="trash-2" />Quitar</button></div>
        }
      </div>
    } @empty { <p class="texto-sec">Sin criterios.</p> }
    @if (editable()) { <button type="button" class="btn btn-secundario agregar" (click)="c.desempate.push({ descripcion: '', componente: null })"><app-icono nombre="plus" />Agregar criterio</button> }
  `,
  styles: `
    .rubro { display: grid; gap: var(--e3); padding: var(--e4) 0 0 var(--e4); border-left: 2px solid var(--neutro-200); }
    .linea { display: grid; grid-template-columns: 90px 1fr 120px; gap: var(--e4); }
    .rangos { max-width: 560px; } .rangos td { vertical-align: top; } .quitar { justify-self: start; }
    @media (max-width: 600px) { .linea { grid-template-columns: minmax(0, 1fr); } }
  `,
  host: { class: 'seccion-reglamento' },
})
export class SeccionCalificacion {
  readonly contenido = input.required<ContenidoDelReglamento>();
  readonly envio = input.required<Envio>();
  readonly editable = input(false);
  protected readonly partes = [{ clave: 'desde', texto: 'Nota desde' }, { clave: 'hasta', texto: 'Hasta' }, { clave: 'puntos', texto: 'Puntos' }] as const;

  protected renombrar(i: number, nombre: string): void { renombrarComponente(this.contenido(), i, nombre); }
  protected quitar(i: number): void { quitarComponente(this.contenido(), i); this.envio().limpiar(); }
  /** Los mensajes se refieren a una posición: al mover una fila dejan de corresponder. */
  protected quitarDe(lista: unknown[], i: number): void { lista.splice(i, 1); this.envio().limpiar(); }
  protected subir(i: number): void {
    const lista = this.contenido().desempate;
    [lista[i - 1], lista[i]] = [lista[i], lista[i - 1]];
    this.envio().limpiar();
  }
  protected agregarComponente(): void { this.contenido().componentes.push({ nombre: '', puntajeMaximo: null!, modo: 'UNICA', rubros: [] }); }
  protected agregarRubro(rubros: RubroDelReglamento[]): void { rubros.push({ literal: '', nombre: '', calculo: 'DIRECTO', puntajeMaximo: null!, puntosPorUnidad: null, ventanaMeses: null, rangos: [] }); }
  protected agregarRango(r: RubroDelReglamento): void { r.rangos.push({ desde: null!, hasta: null!, puntos: null! }); }
  /** Quita lo que el nuevo cálculo no usa. */
  protected calculo(r: RubroDelReglamento, calculo: RubroDelReglamento['calculo']): void {
    r.calculo = calculo;
    if (calculo !== 'POR_UNIDAD') r.puntosPorUnidad = null;
    if (calculo !== 'RANGO' && calculo !== 'RANGO_ACUMULADO') r.rangos = [];
    this.envio().limpiar();
  }
}
