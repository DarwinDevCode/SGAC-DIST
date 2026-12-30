import { DatePipe } from '@angular/common';
import { Component, computed, effect, inject, input, linkedSignal, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Consulta, Envio } from '../../api/consulta';
import { ApiNormativa } from '../../api/normativa';
import { leerProblema } from '../../api/problema';
import type { ContenidoDelReglamento, Reglamento, ResolucionPorRegistrar } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Confirmacion } from '../../ui/confirmacion';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';
import { hoy } from '../../ui/plazos';
import { DatosDeResolucion, SIN_RESOLUCION } from '../cierre/resolucion';
import { SeccionAyudantia } from './seccion-ayudantia';
import { SeccionCalificacion } from './seccion-calificacion';
import { SeccionCondiciones } from './seccion-condiciones';
import { SeccionRequisitos } from './seccion-requisitos';

const VISTAS = [
  { clave: 'condiciones', texto: 'Condiciones', partes: [] as string[] },
  { clave: 'requisitos', texto: 'Requisitos y documentos', partes: ['requisitos[', 'documentos['] },
  { clave: 'calificacion', texto: 'Calificación', partes: ['componentes[', 'desempate['] },
  { clave: 'ayudantia', texto: 'Comisión y ayudantía', partes: ['cargos[', 'modalidades[', 'causales['] },
];
const vistaDe = (campo: string): string => VISTAS.find((v) => v.partes.some((p) => campo.startsWith(p)))?.clave ?? 'condiciones';

/** Una versión del reglamento. Se edita mientras es borrador; una activada solo se consulta o se deroga (CU-10, CU-11; RF-050 a RF-056). */
@Component({
  selector: 'app-reglamento',
  imports: [FormsModule, RouterLink, DatePipe, Campo, DatosDeResolucion, Dialogo, ErrorEnvio, Espera, Icono, Insignia, SeccionAyudantia, SeccionCalificacion, SeccionCondiciones, SeccionRequisitos],
  template: `
    @if (consulta.datos(); as r) {
      <nav class="migas" aria-label="Ubicación"><a routerLink="/gestor/reglamentos">Reglamentos</a> / <span aria-current="page">{{ r.contenido.nombre }}</span></nav>
      <div class="encabezado-vista">
        <div>
          <div class="titulo-estado"><h1>{{ r.contenido.nombre }}</h1><app-insignia [clave]="'reglamento.' + r.etapa" /></div>
          @if (r.vigenteDesde) {
            <p class="subtitulo">Rige desde el {{ r.vigenteDesde | date: 'dd/MM/yyyy' }}@if (r.vigenteHasta) { y {{ r.etapa === 'DEROGADA' ? 'dejó' : 'deja' }} de regir el {{ r.vigenteHasta | date: 'dd/MM/yyyy' }} }@if (r.resolucion; as x) { · {{ x.organo }}, resolución {{ x.numero }} del {{ x.fecha | date: 'dd/MM/yyyy' }} }</p>
          } @else if (r.origen) { <p class="subtitulo">Copia de {{ r.origen }}</p> }
        </div>
        <div class="fila">
          @if (borrador()) {
            <button type="button" class="btn btn-secundario peligro" [disabled]="envio.enviando()" (click)="eliminar(r)">Eliminar</button>
            <button type="button" class="btn btn-secundario" [disabled]="envio.enviando()" (click)="guardar(r)">Guardar</button>
            <button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="prepararActivacion(r)">Activar</button>
          } @else if (!r.vigenteHasta) { <button type="button" class="btn btn-secundario peligro" (click)="abrir('derogar')">Derogar</button> }
        </div>
      </div>
      @if (r.pendientes.length) {
        <div class="franja tono-info pendientes"><app-icono nombre="info" /><div><p class="fuerte">Falta para activarla</p><ul>@for (p of r.pendientes; track p) { <li>{{ p }}</li> }</ul></div></div>
      }
      @if (borrador()) { <app-error-envio [error]="envio.error()" /> }
      <div class="pestanas" role="tablist" aria-label="Partes del reglamento">
        @for (v of vistas; track v.clave) {
          <button type="button" role="tab" [id]="'p-' + v.clave" aria-controls="p-contenido" [attr.aria-selected]="vista() === v.clave" (click)="vista.set(v.clave)">{{ v.texto }}@if (conError().has(v.clave)) { <app-icono nombre="triangle-alert" class="con-error" /><span class="sr-only">, con errores</span> }</button>
        }
      </div>
      <fieldset id="p-contenido" class="seccion contenido" role="tabpanel" [attr.aria-labelledby]="'p-' + vista()" [disabled]="!borrador()" [class.solo-lectura]="!borrador()">
        @switch (vista()) {
          @case ('requisitos') { <app-seccion-requisitos [contenido]="contenido()!" [envio]="envio" [editable]="borrador()" /> }
          @case ('calificacion') { <app-seccion-calificacion [contenido]="contenido()!" [envio]="envio" [editable]="borrador()" /> }
          @case ('ayudantia') { <app-seccion-ayudantia [contenido]="contenido()!" [envio]="envio" [editable]="borrador()" /> }
          @default { <app-seccion-condiciones [contenido]="contenido()!" [envio]="envio" /> }
        }
      </fieldset>
      <app-dialogo [titulo]="dialogo() === 'activar' ? 'Activar versión' : 'Derogar versión'" [abierto]="!!dialogo()" (cerrar)="dialogo.set('')">
        <app-error-envio [error]="cambio.error()" />
        @if (dialogo() === 'activar') {
          <p>Las convocatorias que se publiquen desde esa fecha usarán esta versión. Las ya publicadas conservan la suya. Después de activarla no se puede modificar.</p>
          <app-datos-resolucion [(valor)]="resolucion" [errores]="cambio.campos()" />
          <app-campo para="v-des" etiqueta="Rige desde" [error]="cambio.campos()['vigenteDesde']"><input id="v-des" type="date" [(ngModel)]="fecha" /></app-campo>
        } @else if (dialogo() === 'derogar') {
          <p>Desde esa fecha no se podrán publicar convocatorias hasta que rija otra versión. Las ya publicadas continúan con esta. Si activas una versión nueva, la anterior se deroga sola.</p>
          <app-campo para="v-has" etiqueta="Deja de regir el" [error]="cambio.campos()['vigenteHasta']"><input id="v-has" type="date" [(ngModel)]="fecha" /></app-campo>
        }
        <ng-container pie>
          <button type="button" class="btn btn-secundario" (click)="dialogo.set('')">Cancelar</button>
          @if (dialogo() === 'activar') { <button type="button" class="btn btn-primario" [disabled]="cambio.enviando()" (click)="activar(r.id)">Activar</button> }
          @else { <button type="button" class="btn btn-peligro" [disabled]="cambio.enviando()" (click)="derogar(r.id)">Derogar</button> }
        </ng-container>
      </app-dialogo>
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Reglamento no disponible</h1></div></div>
      <div class="vacio"><p>Esta versión no existe o ya se eliminó.</p><a class="btn btn-secundario" routerLink="/gestor/reglamentos">Ver reglamentos</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .pendientes { margin-bottom: var(--e4); } .contenido { margin-block: var(--e4) 0; } .con-error { margin-left: 6px; color: var(--error-700); }
    app-error-envio { display: block; margin-bottom: var(--e4); }
  `,
})
export class PaginaReglamento {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiNormativa);
  private readonly router = inject(Router);
  private readonly mensajes = inject(Mensajes);
  private readonly confirmacion = inject(Confirmacion);
  protected readonly vistas = VISTAS;
  protected readonly vista = signal('condiciones');
  protected readonly consulta = new Consulta(() => this.api.reglamento(this.id()));
  /** Copia que se edita. */
  protected readonly contenido = linkedSignal<ContenidoDelReglamento | undefined>(() => structuredClone(this.consulta.datos()?.contenido));
  protected readonly borrador = computed(() => this.consulta.datos()?.etapa === 'BORRADOR');
  protected readonly envio = new Envio();
  protected readonly conError = computed(() => new Set(Object.keys(this.envio.campos()).map(vistaDe)));
  protected readonly cambio = new Envio();
  protected readonly dialogo = signal<'' | 'activar' | 'derogar'>('');
  protected readonly resolucion = signal<ResolucionPorRegistrar>(SIN_RESOLUCION);
  protected fecha = '';

  constructor() {
    effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); });
    // Lleva a la primera parte con errores, si no se está viendo una que los tenga
    effect(() => {
      const partes = this.conError();
      untracked(() => { if (partes.size && !partes.has(this.vista())) this.vista.set(VISTAS.find((v) => partes.has(v.clave))!.clave); });
    });
  }

  protected guardar(r: Reglamento, alTerminar?: (r: Reglamento) => void): void {
    void this.envio.hacer(this.api.guardar(r.id, { contenido: this.contenido()!, huella: r.huella }), (nuevo) => {
      this.consulta.datos.set(nuevo);
      if (alTerminar) alTerminar(nuevo);
      else this.mensajes.exito('Borrador guardado.');
    });
  }

  /** Se activa lo que está guardado: primero guarda lo que se acaba de escribir. */
  protected prepararActivacion(r: Reglamento): void {
    const seguir = (x: Reglamento): void => {
      if (x.pendientes.length) this.mensajes.error('Completa lo que falta para activarla.');
      else this.abrir('activar');
    };
    if (JSON.stringify(this.contenido()) === JSON.stringify(r.contenido)) seguir(r);
    else this.guardar(r, seguir);
  }

  protected abrir(cual: 'activar' | 'derogar'): void {
    this.cambio.limpiar();
    this.resolucion.set(SIN_RESOLUCION);
    this.fecha = cual === 'derogar' ? hoy() : '';
    this.dialogo.set(cual);
  }

  protected activar(id: number): void {
    void this.cambio.hacer(this.api.activar(id, { resolucion: { ...this.resolucion(), fecha: this.resolucion().fecha || null }, vigenteDesde: this.fecha || null }), (r) => this.cambiada(r, 'Versión activada.'));
  }

  protected derogar(id: number): void { void this.cambio.hacer(this.api.derogar(id, this.fecha || null), (r) => this.cambiada(r, 'Versión derogada.')); }

  private cambiada(r: Reglamento, texto: string): void {
    this.dialogo.set('');
    this.consulta.datos.set(r);
    this.mensajes.exito(texto);
  }

  protected async eliminar(r: Reglamento): Promise<void> {
    if (!(await this.confirmacion.pedir({ titulo: 'Eliminar borrador', mensaje: `Se eliminará «${r.contenido.nombre}».`, irreversible: true, confirmar: 'Eliminar', peligro: true }))) return;
    this.api.eliminar(r.id).subscribe({
      next: () => { this.mensajes.exito('Borrador eliminado.'); void this.router.navigate(['/gestor/reglamentos']); },
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
