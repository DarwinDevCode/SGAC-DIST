import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, output, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { concatMap } from 'rxjs';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta, Envio } from '../../api/consulta';
import { leerProblema } from '../../api/problema';
import type { Cierre } from '../../api/tipos';
import { descargar } from '../../ui/archivos';
import { Campo } from '../../ui/campo';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Mensajes } from '../../ui/mensajes';
import { Terminar } from './terminar';

/** Incumplimientos, terminación, informe final y certificado de una ayudantía (CU-40 a CU-42 y CU-44). Cada rol ve lo mismo; el servidor dice qué puede hacer. */
@Component({
  selector: 'app-cierre',
  imports: [FormsModule, RouterLink, DatePipe, DecimalPipe, Campo, Dialogo, ErrorEnvio, Espera, Icono, Terminar],
  template: `
    @if (consulta.datos(); as c) {
      <div class="rejilla-mitades">
        <div class="pila">
          <section class="seccion pila" aria-labelledby="t-cer">
            <h2 id="t-cer">Certificado</h2>
            @if (c.certificado; as x) {
              <dl class="datos renglones">
                <dt>Horas validadas</dt><dd>{{ x.horas ?? c.horas | number: '1.0-2' }} h</dd>
                <dt>Autorizado por</dt><dd>{{ x.autorizadoPor }}, {{ x.autorizadoEn | date: 'dd/MM/yyyy' : '-0500' }}</dd>
                @if (x.resolucion) { <dt>Resolución</dt><dd>{{ x.resolucion }}</dd> }
                @if (x.emitidoEn) { <dt>Emitido</dt><dd>{{ x.emitidoEn | date: 'dd/MM/yyyy' : '-0500' }}</dd><dt>Código</dt><dd>{{ x.codigo }}</dd> }
              </dl>
              @if (c.acciones.certificado && !x.emitidoEn && c.actividadesSinAprobar) {
                <div class="franja tono-aviso"><app-icono nombre="triangle-alert" /><p>{{ c.actividadesSinAprobar === 1 ? 'Una actividad no está aprobada y no contará' : c.actividadesSinAprobar + ' actividades no están aprobadas y no contarán' }}. Al obtener el certificado, las horas ya no cambian.</p></div>
              }
              @if (c.acciones.certificado || x.emitidoEn) { <div><button type="button" class="btn btn-primario" [disabled]="bajando()" (click)="certificado(c)"><app-icono nombre="download" />Descargar certificado</button></div> }
              @else { <p class="texto-sec">El ayudante todavía no lo ha obtenido.</p> }
            } @else { <p>{{ c.faltante }}</p> }
          </section>
          @if (c.informeFinal || c.acciones.informeFinal) {
            <section class="seccion pila" aria-labelledby="t-fin">
              <div class="fila separada"><h2 id="t-fin">Informe final</h2>@if (c.acciones.informeFinal) { <button type="button" class="btn btn-pequeno" [class.btn-primario]="!c.informeFinal" [class.btn-secundario]="!!c.informeFinal" (click)="abrirInforme(c)">{{ c.informeFinal ? 'Corregir' : 'Registrar' }}</button> }</div>
              @if (c.informeFinal; as i) {
                <p class="fuerte">Rendimiento {{ i.favorable ? 'favorable' : 'no favorable' }}</p>
                @if (i.comentario) { <p class="texto-largo">{{ i.comentario }}</p> }
                <p class="texto-sec pequeno">{{ i.docente }}, {{ i.registradoEn | date: 'dd/MM/yyyy' : '-0500' }}</p>
              } @else { <p>El período terminó. Valora el rendimiento del ayudante para cerrar la ayudantía.</p> }
            </section>
          }
        </div>
        <div class="pila">
          <section class="hoja" aria-labelledby="t-inc">
            <div class="hoja-cab"><h2 id="t-inc">Incumplimientos</h2>@if (c.acciones.incumplimiento) { <button type="button" class="btn btn-secundario btn-pequeno" (click)="abrirIncumplimiento()">Registrar</button> }</div>
            @if (c.causalDePerdida && !c.terminacion) { <div class="hoja-cuerpo"><div class="franja tono-aviso"><app-icono nombre="triangle-alert" /><p>Supera los {{ c.umbral }} que tolera el reglamento: es causal de pérdida.</p></div></div> }
            @if (c.incumplimientos.length) {
              <ul class="lista">@for (i of c.incumplimientos; track i.id) { <li><div class="crece"><p class="fuerte">{{ i.fecha | date: 'dd/MM/yyyy' }}</p><p class="texto-largo">{{ i.descripcion }}</p><p class="texto-sec pequeno">{{ i.docente }}</p></div></li> }</ul>
            } @else { <div class="hoja-cuerpo"><p class="texto-sec">No hay incumplimientos registrados.</p></div> }
          </section>
          @if (c.terminacion; as t) {
            <section class="seccion pila" aria-labelledby="t-ter">
              <h2 id="t-ter">{{ t.tipo === 'PERDIDA' ? 'Pérdida de la ayudantía' : 'Finalización anticipada' }}</h2>
              <dl class="datos renglones">
                <dt>Causa</dt><dd>{{ t.causal }}</dd>
                <dt>Fecha</dt><dd>{{ t.fecha | date: 'dd/MM/yyyy' }}</dd>
                @if (t.resolucion) { <dt>Resolución</dt><dd>{{ t.resolucion }}</dd> }
                @if (t.detalle) { <dt>Detalle</dt><dd class="texto-largo">{{ t.detalle }}</dd> }
                @if (t.respaldo) { <dt>Respaldo</dt><dd><button type="button" class="btn-enlace" (click)="respaldo(t.respaldo)">{{ t.respaldo }}</button></dd> }
                <dt>Registrada por</dt><dd>{{ t.registradaPor }}, {{ t.registradaEn | date: 'dd/MM/yyyy' : '-0500' }}</dd>
                @if (c.reemplazadaPor; as r) { <dt>Reemplazo</dt><dd>@if (enlaza()) { <a [routerLink]="['..', r.id]">{{ r.estudiante }}</a> } @else { {{ r.estudiante }} }</dd> }
              </dl>
              @if (c.acciones.reemplazo) { <div><a class="btn btn-primario" routerLink="reemplazo">Designar reemplazo</a></div> }
              @else if (enlaza() && c.reemplazadaPor) { <div><a class="btn btn-secundario" routerLink="reemplazo">Ver orden de reemplazo</a></div> }
            </section>
          } @else if (c.acciones.terminacion) {
            <section class="seccion pila" aria-labelledby="t-ter"><h2 id="t-ter">Terminación</h2><p>Si la ayudantía termina antes de su período, registra la causa para liberar el cupo.</p>
              <div><button type="button" class="btn btn-secundario" (click)="terminando.set(true)">Registrar terminación</button></div></section>
          }
          @if (c.reemplaza; as r) { <section class="seccion"><p>Reemplaza a @if (enlaza()) { <a [routerLink]="['..', r.id]">{{ r.estudiante }}</a> } @else { {{ r.estudiante }} }.</p></section> }
        </div>
      </div>

      <app-terminar [ayudantia]="ayudantia()" [cierre]="c" [abierto]="terminando()" (cerrar)="terminando.set(false)" (terminada)="listo($event, 'Terminación registrada.')" />
      <app-dialogo titulo="Registrar incumplimiento" [abierto]="incumple()" (cerrar)="incumple.set(false)">
        @if (incumple()) {
          <app-error-envio [error]="envio.error()" />
          <p>Se avisará al coordinador y al Decano.</p>
          <app-campo para="i-fec" etiqueta="Fecha" [error]="envio.campos()['fecha']"><input id="i-fec" type="date" [min]="c.acciones.desde" [max]="c.acciones.hasta" [(ngModel)]="fecha" /></app-campo>
          <app-campo para="i-des" etiqueta="Qué tarea no se cumplió" [error]="envio.campos()['descripcion']"><textarea id="i-des" maxlength="500" [(ngModel)]="texto"></textarea></app-campo>
        }
        <ng-container pie><button type="button" class="btn btn-secundario" (click)="incumple.set(false)">Cancelar</button><button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="registrarIncumplimiento()">Registrar</button></ng-container>
      </app-dialogo>
      <app-dialogo titulo="Informe final" [abierto]="informa()" (cerrar)="informa.set(false)">
        @if (informa()) {
          <app-error-envio [error]="envio.error()" />
          <p>{{ c.horas | number: '1.0-2' }} horas validadas@if (c.actividadesSinAprobar) { y {{ c.actividadesSinAprobar }} {{ c.actividadesSinAprobar === 1 ? 'actividad' : 'actividades' }} sin aprobar}.</p>
          <fieldset [class.con-error]="!!envio.campos()['favorable']"><legend>Rendimiento del ayudante <span class="obligatorio" aria-hidden="true">*</span></legend>
            <label class="opcion"><input type="radio" name="favorable" [value]="true" [(ngModel)]="favorable" />Favorable</label>
            <label class="opcion"><input type="radio" name="favorable" [value]="false" [(ngModel)]="favorable" />No favorable</label>
            @if (envio.campos()['favorable']; as e) { <span class="error-campo">{{ e }}</span> }
          </fieldset>
          <app-campo para="f-com" etiqueta="Comentario" [opcional]="favorable !== false" [error]="envio.campos()['comentario']"><textarea id="f-com" maxlength="2000" [(ngModel)]="texto"></textarea></app-campo>
        }
        <ng-container pie><button type="button" class="btn btn-secundario" (click)="informa.set(false)">Cancelar</button><button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="registrarInforme()">Guardar informe</button></ng-container>
      </app-dialogo>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `.separada { justify-content: space-between; } .texto-largo { white-space: pre-line; overflow-wrap: anywhere; } fieldset { border: 0; margin: 0; padding: 0; } legend { padding: 0; font-weight: 600; }`,
})
export class CierreDeAyudantia {
  readonly ayudantia = input.required<number>();
  /** Si quien consulta puede abrir la ayudantía del reemplazo. */
  readonly enlaza = input(false);
  /** Avisa que el estado de la ayudantía pudo cambiar. */
  readonly cambio = output<void>();
  private readonly api = inject(ApiAyudantias);
  private readonly mensajes = inject(Mensajes);
  protected readonly consulta = new Consulta(() => this.api.cierre(this.ayudantia()));
  protected readonly envio = new Envio();
  protected readonly terminando = signal(false);
  protected readonly incumple = signal(false);
  protected readonly informa = signal(false);
  protected readonly bajando = signal(false);
  protected fecha = '';
  protected texto = '';
  protected favorable: boolean | null = null;
  private readonly hoy = computed(() => this.consulta.datos()?.acciones.hasta ?? '');

  constructor() { effect(() => { if (this.ayudantia()) untracked(() => this.consulta.cargar()); }); }

  protected abrirIncumplimiento(): void { this.envio.limpiar(); this.fecha = this.hoy(); this.texto = ''; this.incumple.set(true); }
  protected registrarIncumplimiento(): void {
    void this.envio.hacer(this.api.incumplio(this.ayudantia(), { fecha: this.fecha || null, descripcion: this.texto }), (c) => this.listo(c, 'Incumplimiento registrado.'));
  }

  protected abrirInforme(c: Cierre): void {
    this.envio.limpiar();
    this.favorable = c.informeFinal?.favorable ?? null;
    this.texto = c.informeFinal?.comentario ?? '';
    this.informa.set(true);
  }
  protected registrarInforme(): void {
    void this.envio.hacer(this.api.informeFinal(this.ayudantia(), { favorable: this.favorable, comentario: this.texto }), (c) => this.listo(c, 'Informe final guardado.'));
  }

  protected listo(c: Cierre, mensaje: string): void {
    this.terminando.set(false);
    this.incumple.set(false);
    this.informa.set(false);
    this.consulta.datos.set(c);
    this.mensajes.exito(mensaje);
    this.cambio.emit();
  }

  /** La primera vez lo emite; después descarga siempre el mismo. */
  protected certificado(c: Cierre): void {
    const id = this.ayudantia();
    const pedido = c.certificado?.emitidoEn ? this.api.certificado(id) : this.api.emitir(id).pipe(concatMap((nuevo) => { this.consulta.datos.set(nuevo); return this.api.certificado(id); }));
    this.bajar(pedido, 'Certificado de ayudantía.pdf');
  }
  protected respaldo(nombre: string): void { this.bajar(this.api.respaldo(this.ayudantia()), nombre); }

  private bajar(pedido: ReturnType<ApiAyudantias['certificado']>, nombre: string): void {
    this.bajando.set(true);
    pedido.subscribe({ next: (b) => { this.bajando.set(false); descargar(b, nombre); }, error: (e) => { this.bajando.set(false); this.mensajes.error(leerProblema(e).mensaje); } });
  }
}
