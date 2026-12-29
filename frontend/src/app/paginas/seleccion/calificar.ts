import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, input, linkedSignal, output, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Envio } from '../../api/consulta';
import { ApiSeleccion } from '../../api/seleccion';
import type { DatosDeRubro, EvaluacionDeComponente, EvaluacionDePostulacion, OrdenDeMerito, RubroDeEvaluacion } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { CamposResolucion, resolucionNueva } from '../../ui/campos-resolucion';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Mensajes } from '../../ui/mensajes';
import { Puestos } from './puestos';

interface Dato { descripcion: string; valor: number | null; idDocumento: number | null; }
const nuevo = (): Dato => ({ descripcion: '', valor: null, idDocumento: null });

/**
 * Formulario de un componente del modelo de evaluación (CU-24, CU-26) y su corrección cuando la asignatura ya se cerró (CU-30). Los rubros, sus tablas y sus topes llegan del reglamento;
 * los puntos los calcula el servidor al guardar.
 */
@Component({
  selector: 'app-calificar',
  imports: [FormsModule, DatePipe, DecimalPipe, Campo, CamposResolucion, Dialogo, ErrorEnvio, Icono, Puestos],
  template: `
    @let c = evaluacion().componente;
    <section class="hoja" [attr.aria-labelledby]="'t-c' + c.id">
      <div class="hoja-cab"><h2 [id]="'t-c' + c.id">{{ c.nombre }}</h2>
        @if (evaluacion().puntaje.puntaje !== null) { <p class="total"><strong>{{ evaluacion().puntaje.puntaje | number: '1.2-2' }}</strong> de {{ c.puntajeMaximo | number: '1.0-2' }}@if (!evaluacion().puntaje.completo) { <span class="texto-sec">, falta calificar</span> }</p> }</div>
      @if (evaluacion().calificaciones.length) {
        <ul class="lista hechas">
          @for (x of evaluacion().calificaciones; track x.integrante) {
            <li><div class="crece"><p>{{ x.integrante }}</p><p class="texto-sec pequeno">{{ x.cargo }}, {{ x.registradaEn | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}</p></div>
              @if (c.modo === 'PROMEDIO') { <p class="fuerte">{{ x.puntaje | number: '1.2-2' }}</p> }</li>
          }
        </ul>
      }
      @if (evaluacion().impedimento && !corrigiendo()) {
        <div class="hoja-cuerpo pila-8">
          <p class="texto-sec">{{ evaluacion().impedimento }}</p>
          @if (registrada(); as r) {
            <dl class="datos renglones">@for (x of c.rubros; track x.id) { <dt>{{ x.nombre }}</dt><dd>{{ puntos(x) | number: '1.2-2' }}</dd> }</dl>
          }
          @if (evaluacion().corregible) { <div><button type="button" class="btn btn-secundario" (click)="corrigiendo.set(true)">Corregir</button></div> }
        </div>
      } @else {
        <form class="hoja-cuerpo pila" (ngSubmit)="corrigiendo() ? revisar() : guardar()">
          <app-error-envio [error]="envio.error()" />
          @for (r of c.rubros; track r.id) {
            @let ds = datos()[r.id];
            @if (r.calculo === 'RANGO' || r.calculo === 'DIRECTO') {
              <div class="rubro"><app-campo [para]="'r' + r.id" [etiqueta]="r.nombre" [ayuda]="ayuda(r)" [error]="envio.campos()['rubros[' + r.id + ']']">
                <input type="number" min="0" step="0.01" class="corto" [id]="'r' + r.id" [name]="'r' + r.id" [(ngModel)]="ds[0].valor" /></app-campo>@if (puntos(r) !== null) { <p class="puntos">{{ puntos(r) | number: '1.2-2' }}</p> }</div>
            } @else {
              <fieldset class="grupo">
                <legend>{{ r.nombre }}@if (puntos(r) !== null) { <span class="puntos">{{ puntos(r) | number: '1.2-2' }}</span> }</legend>
                <p class="ayuda">{{ ayuda(r) }}</p>
                @if (r.calculo === 'RANGO_ACUMULADO') {
                  <div class="semestres">
                    @for (d of ds; track d; let i = $index) {
                      <app-campo [para]="'r' + r.id + '-' + i" [etiqueta]="'Semestre ' + (i + 1)" [error]="envio.campos()['rubros[' + r.id + '][' + i + ']']">
                        <input type="number" min="0" step="0.01" [id]="'r' + r.id + '-' + i" [name]="'r' + r.id + '-' + i" [(ngModel)]="d.valor" /></app-campo>
                    }
                  </div>
                  <div class="fila"><button type="button" class="btn btn-secundario btn-pequeno" (click)="agregar(ds)"><app-icono nombre="plus" />Agregar semestre</button>
                    @if (ds.length > 1) { <button type="button" class="btn btn-texto btn-pequeno" (click)="ds.pop()">Quitar el último</button> }</div>
                } @else {
                  @for (d of ds; track d; let i = $index) {
                    <div class="unidad">
                      <app-campo [para]="'r' + r.id + '-' + i" etiqueta="Descripción" [error]="envio.campos()['rubros[' + r.id + '][' + i + ']']"><input maxlength="120" [id]="'r' + r.id + '-' + i" [name]="'r' + r.id + '-' + i" [(ngModel)]="d.descripcion" /></app-campo>
                      <app-campo [para]="'d' + r.id + '-' + i" etiqueta="Respaldo (opcional)" [opcional]="true">
                        <select [id]="'d' + r.id + '-' + i" [name]="'d' + r.id + '-' + i" [(ngModel)]="d.idDocumento"><option [ngValue]="null">Ninguno</option>@for (x of postulacion().documentos; track x.id) { <option [ngValue]="x.id">{{ x.tipo }}</option> }</select></app-campo>
                      <button type="button" class="btn btn-texto" (click)="ds.splice(i, 1)" [attr.aria-label]="'Quitar ' + (d.descripcion || 'la fila ' + (i + 1))"><app-icono nombre="trash-2" /></button>
                    </div>
                  }
                  <div><button type="button" class="btn btn-secundario btn-pequeno" (click)="agregar(ds)"><app-icono nombre="plus" />Agregar</button></div>
                }
                @if (envio.campos()['rubros[' + r.id + ']']; as e) { <p class="error-campo" role="alert">{{ e }}</p> }
              </fieldset>
            }
          }
          @if (corrigiendo()) {
            <fieldset class="grupo">
              <legend>Corrección</legend>
              <app-campo [para]="'motivo-' + c.id" etiqueta="Motivo" [error]="envio.campos()['motivo']"><textarea rows="3" maxlength="500" [id]="'motivo-' + c.id" name="motivo" [(ngModel)]="motivo"></textarea></app-campo>
              @if (postulacion().resultadosPublicados) {
                <p class="ayuda">Los resultados ya se publicaron. Escribe la resolución que autoriza el cambio.</p>
                <app-campos-resolucion [resolucion]="resolucion" [errores]="envio.campos()" />
              }
            </fieldset>
            <div class="fila"><button type="submit" class="btn btn-primario" [disabled]="envio.enviando()">Ver el nuevo orden</button><button type="button" class="btn btn-secundario" (click)="cancelar()">Cancelar</button></div>
          } @else {
            <div class="fila"><button type="submit" class="btn btn-primario" [disabled]="envio.enviando()">{{ registrada() ? 'Guardar cambios' : 'Guardar calificación' }}</button><ng-content /></div>
          }
        </form>
      }
      @if (evaluacion().corregible) {
        <app-dialogo titulo="Nuevo orden de mérito" [ancho]="true" [abierto]="!!previa()" (cerrar)="previa.set(null)">
          <app-error-envio [error]="confirmacion.error()" />
          @if (previa(); as v) { <app-puestos class="previa" [vista]="v" [componentes]="componentes()" [asignatura]="postulacion().asignatura" [errores]="confirmacion.campos()" /> }
          <p>Se generará un acta nueva{{ postulacion().resultadosPublicados ? ' y los postulantes a quienes les cambie el resultado recibirán un aviso' : '' }}.</p>
          <ng-container pie>
            <button type="button" class="btn btn-secundario" (click)="previa.set(null)">Cancelar</button>
            <button type="button" class="btn btn-primario" [disabled]="confirmacion.enviando()" (click)="corregir()">Corregir</button>
          </ng-container>
        </app-dialogo>
      }
    </section>
  `,
  styles: `
    .total { font-size: var(--t-dato); } .total strong { font-size: var(--t-base, 1rem); }
    .hechas { border-bottom: var(--borde); }
    .grupo { border: 0; margin: 0; padding: 0; min-width: 0; display: flex; flex-direction: column; gap: var(--e3); }
    .grupo legend { font-weight: 600; font-size: var(--t-dato); padding: 0; width: 100%; display: flex; justify-content: space-between; gap: var(--e4); }
    .grupo + .grupo, .rubro + .grupo, .grupo + .rubro { border-top: 1px solid var(--neutro-100); padding-top: var(--e4); }
    .ayuda { color: var(--neutro-600); font-size: var(--t-nota); }
    .rubro { display: flex; justify-content: space-between; gap: var(--e4); }
    .puntos { font-weight: 600; font-variant-numeric: tabular-nums; color: var(--verde-800); }
    .corto { max-width: 130px; }
    .semestres { display: grid; grid-template-columns: repeat(auto-fill, minmax(118px, 1fr)); gap: var(--e3); }
    .unidad { display: grid; grid-template-columns: minmax(0, 1fr) 220px 44px; gap: var(--e3); }
    .unidad .btn { align-self: start; margin-top: 27px; padding-inline: 10px; }
    .previa { display: block; margin-inline: calc(-1 * var(--e6)); }
    @media (max-width: 767px) { .previa { margin-inline: -16px; } .unidad { grid-template-columns: minmax(0, 1fr) 44px; } .unidad app-campo:first-child { grid-column: 1 / -1; } }
  `,
})
export class Calificar {
  readonly postulacion = input.required<EvaluacionDePostulacion>();
  readonly evaluacion = input.required<EvaluacionDeComponente>();
  readonly guardada = output<EvaluacionDePostulacion>();
  private readonly api = inject(ApiSeleccion);
  private readonly mensajes = inject(Mensajes);
  protected readonly envio = new Envio();
  /** En los méritos hay una sola calificación, de quien sea; en la oposición, la de quien consulta. */
  protected readonly registrada = computed(() => this.evaluacion().calificaciones.find((x) => x.propia || this.evaluacion().componente.modo === 'UNICA'));
  protected readonly datos = linkedSignal<Record<number, Dato[]>>(() => this.registrados());

  protected readonly corrigiendo = signal(false);
  protected readonly confirmacion = new Envio();
  /** El orden de mérito que resultaría; la comisión lo revisa antes de corregir. */
  protected readonly previa = signal<OrdenDeMerito | null>(null);
  protected readonly componentes = computed(() => this.postulacion().componentes.map((x) => x.componente));
  protected motivo = '';
  protected resolucion = resolucionNueva();
  private readonly puestos = viewChild(Puestos);

  protected puntos(r: RubroDeEvaluacion): number | null { return this.registrada()?.rubros.find((x) => x.idRubro === r.id)?.puntos ?? null; }

  protected ayuda(r: RubroDeEvaluacion): string {
    const n = (v: number) => v.toLocaleString('es-EC');
    const tope = `Hasta ${n(r.puntajeMaximo)} puntos.`;
    if (r.calculo === 'RANGO') return `Sobre 10. ${tope} Declaró ${n(this.postulacion().declarados.calificacion)}.`;
    if (r.calculo === 'RANGO_ACUMULADO') return `Sobre 10. ${tope}`;
    if (r.calculo === 'POR_UNIDAD') return `${n(r.puntosPorUnidad!)} ${r.puntosPorUnidad === 1 ? 'punto' : 'puntos'} por cada uno${r.ventanaMeses ? `, de los últimos ${r.ventanaMeses} meses` : ''}. ${tope}`;
    return tope;
  }

  protected agregar(datos: Dato[]): void { datos.push(nuevo()); }

  protected guardar(): void {
    void this.envio.hacer(this.api.calificar(this.postulacion().id, this.evaluacion().componente.id, this.rubros()), (e) => {
      this.guardada.emit(e);
      this.mensajes.exito('Calificación guardada.');
    });
  }

  protected revisar(): void {
    const r = this.resolucion;
    const publicados = this.postulacion().resultadosPublicados;
    const faltan = {
      ...(!this.motivo.trim() && { motivo: 'Escribe el motivo de la corrección.' }),
      ...(publicados && !r.organo.trim() && { 'resolucion.organo': 'Escribe el órgano que la emitió.' }),
      ...(publicados && !r.numero.trim() && { 'resolucion.numero': 'Escribe el número de la resolución.' }),
      ...(publicados && !r.fecha && { 'resolucion.fecha': 'Indica la fecha de la resolución.' }),
    };
    if (this.envio.rechazar(faltan)) return;
    this.confirmacion.limpiar();
    void this.envio.hacer(this.api.previaDeCorreccion(this.postulacion().id, this.pedido()), (v) => this.previa.set(v));
  }

  protected async corregir(): Promise<void> {
    const tabla = this.puestos()!;
    if (this.confirmacion.rechazar(tabla.pendientes())) return;
    await this.confirmacion.hacer(this.api.corregir(this.postulacion().id, { ...this.pedido(), ...tabla.pedido() }), (e) => {
      this.cancelar();
      this.guardada.emit(e);
      this.mensajes.exito('Calificación corregida.');
    });
    // Lo que se corrige en el formulario se señala allí
    const campos = this.confirmacion.campos();
    if (Object.keys(campos).some((k) => !k.startsWith('desempates'))) { this.previa.set(null); this.envio.rechazar(campos); }
  }

  protected cancelar(): void {
    this.previa.set(null);
    this.corrigiendo.set(false);
    this.envio.limpiar();
    this.motivo = '';
    this.resolucion = resolucionNueva();
    this.datos.set(this.registrados());
  }

  private pedido() {
    return { idComponente: this.evaluacion().componente.id, rubros: this.rubros(), motivo: this.motivo, resolucion: this.postulacion().resultadosPublicados ? this.resolucion : null, orden: [], desempates: [] };
  }

  private rubros(): DatosDeRubro[] {
    return this.evaluacion().componente.rubros.map((r) => ({
      idRubro: r.id,
      datos: this.datos()[r.id].map((d) => ({ descripcion: d.descripcion || null, valor: r.calculo === 'POR_UNIDAD' ? 1 : d.valor, idDocumento: d.idDocumento })),
    }));
  }

  private registrados(): Record<number, Dato[]> { return Object.fromEntries(this.evaluacion().componente.rubros.map((r) => [r.id, this.iniciales(r)])); }

  private iniciales(r: RubroDeEvaluacion): Dato[] {
    const previa = this.registrada()?.rubros.find((x) => x.idRubro === r.id);
    if (previa) {
      if (r.calculo === 'DIRECTO') return [{ ...nuevo(), valor: previa.puntos }];
      return previa.datos.map((d) => ({ descripcion: d.descripcion ?? '', valor: d.valor, idDocumento: d.idDocumento }));
    }
    if (r.calculo === 'POR_UNIDAD') return [];
    // Quien cursa el sexto semestre tiene el promedio de los cinco anteriores
    const filas = r.calculo === 'RANGO_ACUMULADO' ? Math.max(1, this.postulacion().declarados.semestre - 1) : 1;
    return Array.from({ length: filas }, nuevo);
  }
}
