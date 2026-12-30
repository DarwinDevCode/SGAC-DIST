import { Component, computed, effect, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiAyudantias } from '../../api/ayudantias';
import { Envio } from '../../api/consulta';
import type { Cierre, ResolucionPorRegistrar } from '../../api/tipos';
import { Adjunto } from '../../ui/adjunto';
import { Campo } from '../../ui/campo';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { DatosDeResolucion, SIN_RESOLUCION, oNada } from './resolucion';

/** Pérdida de la ayudantía o finalización antes de tiempo (CU-41; RF-035, RF-063). */
@Component({
  selector: 'app-terminar',
  imports: [FormsModule, Adjunto, Campo, Dialogo, ErrorEnvio, Icono, DatosDeResolucion],
  template: `
    <app-dialogo titulo="Registrar terminación" [abierto]="abierto()" (cerrar)="cerrar.emit()">
      @if (abierto()) {
        <app-error-envio [error]="envio.error()" />
        <app-campo para="t-cau" etiqueta="Causa" [error]="envio.campos()['idCausal']">
          <select id="t-cau" [ngModel]="idCausal()" (ngModelChange)="idCausal.set($event)">
            <option [ngValue]="null">Elige la causa</option>
            <optgroup label="Pérdida de la ayudantía">@for (c of causas('PERDIDA'); track c.id) { <option [ngValue]="c.id">{{ c.descripcion }}</option> }</optgroup>
            <optgroup label="Finalización anticipada">@for (c of causas('FINALIZACION'); track c.id) { <option [ngValue]="c.id">{{ c.descripcion }}</option> }</optgroup>
          </select>
        </app-campo>
        @if (pierde()) {
          <div class="franja tono-aviso"><app-icono nombre="triangle-alert" /><p>El estudiante quedará inhabilitado para nuevas postulaciones.@if (cierre().incumplimientos.length; as n) { Tiene {{ n }} {{ n === 1 ? 'incumplimiento registrado' : 'incumplimientos registrados' }}. }</p></div>
        }
        <app-campo para="t-fec" etiqueta="Fecha en que terminó" [error]="envio.campos()['fecha']"><input id="t-fec" type="date" [min]="cierre().acciones.desde" [max]="cierre().acciones.hasta" [(ngModel)]="fecha" /></app-campo>
        <app-campo para="t-det" etiqueta="Detalle" [opcional]="true" [error]="envio.campos()['detalle']"><textarea id="t-det" maxlength="500" [(ngModel)]="detalle"></textarea></app-campo>
        <app-datos-resolucion [(valor)]="resolucion" [errores]="envio.campos()" [opcional]="!pierde()" />
        <app-adjunto para="t-arc" etiqueta="Respaldo" [formatos]="['PDF', 'JPG', 'PNG']" [maximoMb]="5" [opcional]="true" [archivo]="elegido()" [error]="envio.campos()['archivo']" (elegido)="archivo.set($event)" (quitado)="archivo.set(null)" />
        <p class="texto-sec">La terminación no se puede deshacer.</p>
      }
      <ng-container pie>
        <button type="button" class="btn btn-secundario" (click)="cerrar.emit()">Cancelar</button>
        <button type="button" class="btn btn-peligro" [disabled]="envio.enviando()" (click)="terminar()">Terminar ayudantía</button>
      </ng-container>
    </app-dialogo>
  `,
})
export class Terminar {
  readonly ayudantia = input.required<number>();
  readonly cierre = input.required<Cierre>();
  readonly abierto = input(false);
  readonly cerrar = output<void>();
  readonly terminada = output<Cierre>();
  private readonly api = inject(ApiAyudantias);
  protected readonly envio = new Envio();
  protected readonly idCausal = signal<number | null>(null);
  protected readonly resolucion = signal<ResolucionPorRegistrar>(SIN_RESOLUCION);
  protected readonly archivo = signal<File | null>(null);
  protected readonly elegido = computed(() => { const a = this.archivo(); return a && { nombre: a.name, tamano: a.size }; });
  protected readonly pierde = computed(() => this.cierre().acciones.causales.find((c) => c.id === this.idCausal())?.tipo === 'PERDIDA');
  protected fecha = '';
  protected detalle = '';

  constructor() {
    effect(() => {
      if (!this.abierto()) return;
      this.envio.limpiar();
      this.idCausal.set(null);
      this.resolucion.set(SIN_RESOLUCION);
      this.archivo.set(null);
      this.fecha = '';
      this.detalle = '';
    });
  }

  protected causas(tipo: string) { return this.cierre().acciones.causales.filter((c) => c.tipo === tipo); }

  protected terminar(): void {
    const datos = { idCausal: this.idCausal(), fecha: this.fecha || null, detalle: this.detalle, resolucion: oNada(this.resolucion()) };
    void this.envio.hacer(this.api.terminar(this.ayudantia(), datos, this.archivo()), (c) => this.terminada.emit(c));
  }
}
