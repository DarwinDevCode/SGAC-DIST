import { DatePipe } from '@angular/common';
import { Component, computed, effect, inject, input, linkedSignal, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiComision } from '../../api/comision';
import { Consulta, Envio } from '../../api/consulta';
import type { CargoDeComision, Comision, IntegranteDeComision } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';

interface Puesto { cargo: CargoDeComision; idUsuario: number | null; }

/**
 * Comisión de selección (CU-23; RF-020, RF-060). Mientras no haya calificado se puede registrar de nuevo; después, solo se
 * reemplaza a una persona y queda el historial.
 */
@Component({
  selector: 'app-comision',
  imports: [FormsModule, RouterLink, DatePipe, Campo, Dialogo, ErrorEnvio, Espera, Icono],
  template: `
    @if (consulta.datos(); as c) {
      <nav class="migas" aria-label="Ubicación"><a routerLink="/coordinador/convocatorias">Convocatorias</a> / <a [routerLink]="['/coordinador/convocatorias', c.idConvocatoria]">{{ c.convocatoria }}</a> / <span aria-current="page">Comisión</span></nav>
      <div class="encabezado-vista"><div><h1>Comisión de selección</h1><p class="subtitulo">{{ c.convocatoria }}</p></div></div>
      @if (c.resolucion && c.faltantes.length) {
        <div class="franja tono-aviso falta"><app-icono nombre="triangle-alert" /><div><p>La comisión no puede calificar todavía:</p><ul>@for (f of c.faltantes; track f) { <li>{{ f }}</li> }</ul></div></div>
      }
      @if (editando()) {
        <form class="pila contenido-max" (ngSubmit)="guardar(c)">
          <app-error-envio [error]="envio.error() || envio.campos()['integrantes'] || ''" />
          <section class="seccion pila" aria-labelledby="t-res">
            <h2 id="t-res">Resolución que la designa</h2>
            <div class="tres">
              <app-campo para="c-org" etiqueta="Órgano" [error]="envio.campos()['resolucion.organo']"><input id="c-org" name="organo" maxlength="60" [(ngModel)]="organo" /></app-campo>
              <app-campo para="c-num" etiqueta="Número" [error]="envio.campos()['resolucion.numero']"><input id="c-num" name="numero" maxlength="60" [(ngModel)]="numero" /></app-campo>
              <app-campo para="c-fec" etiqueta="Fecha" [error]="envio.campos()['resolucion.fecha']"><input id="c-fec" name="fecha" type="date" [(ngModel)]="fecha" /></app-campo>
            </div>
          </section>
          <section class="seccion pila" aria-labelledby="t-int">
            <h2 id="t-int">Integrantes</h2>
            @for (p of puestos(); track $index; let i = $index) {
              <app-campo [para]="'c-p' + i" [etiqueta]="p.cargo.nombre" [ayuda]="p.cargo.descripcion" [error]="errorDe(p)">
                <select [id]="'c-p' + i" [name]="'puesto' + i" [(ngModel)]="p.idUsuario"><option [ngValue]="null">Sin designar</option>@for (x of c.candidatos; track x.id) { <option [ngValue]="x.id">{{ x.nombre }}</option> }</select>
              </app-campo>
            }
          </section>
          <div class="fila">
            <button type="submit" class="btn btn-primario" [disabled]="envio.enviando()">Guardar comisión</button>
            @if (c.resolucion) { <button type="button" class="btn btn-secundario" (click)="cancelar()">Cancelar</button> }
          </div>
        </form>
      } @else if (c.resolucion; as r) {
        <div class="hoja contenido-max">
          <div class="hoja-cab"><h2>Integrantes</h2>@if (c.corregible) { <button type="button" class="btn btn-secundario btn-pequeno" (click)="editar(c)"><app-icono nombre="pencil" />Editar</button> }</div>
          <ul class="lista integrantes">
            @for (i of activos(); track i.id) {
              <li><div><p class="fuerte">{{ i.nombre }}</p><p class="texto-sec pequeno">{{ cargoDe(c, i) }}</p></div>
                @if (c.reemplazable) { <button type="button" class="btn btn-texto btn-pequeno" (click)="abrir(i)" [attr.aria-label]="'Reemplazar a ' + i.nombre">Reemplazar</button> }</li>
            }
          </ul>
        </div>
        <p class="texto-sec resolucion">Designada por {{ r.organo }}, resolución {{ r.numero }} del {{ r.fecha | date: 'dd/MM/yyyy' }}.</p>
        @if (anteriores().length) {
          <section class="seccion pila-8 contenido-max" aria-labelledby="t-ant">
            <h2 id="t-ant">Reemplazos</h2>
            <ul class="lista">
              @for (i of anteriores(); track i.id) {
                <li><div><p class="fuerte">{{ i.nombre }}<span class="texto-sec normal">, {{ cargoDe(c, i) }} hasta el {{ i.hasta | date: 'dd/MM/yyyy' : '-0500' }}</span></p><p>{{ i.motivoReemplazo }}</p><p class="texto-sec pequeno">{{ i.documentoReemplazo }}</p></div></li>
              }
            </ul>
          </section>
        }
      } @else { <div class="vacio"><p>Esta convocatoria no tiene comisión.</p></div> }
      <app-dialogo titulo="Reemplazar integrante" [abierto]="!!sale()" (cerrar)="sale.set(null)">
        <app-error-envio [error]="reemplazo.error()" />
        @if (sale(); as s) {
          <p>{{ s.nombre }} dejará la comisión. Lo que ya calificó se conserva.</p>
          <app-campo para="r-quien" etiqueta="Quién ocupa su lugar" [error]="reemplazo.campos()['idUsuario']">
            <select id="r-quien" name="entra" [(ngModel)]="entra"><option [ngValue]="null">Elige a una persona</option>@for (x of disponibles(); track x.id) { <option [ngValue]="x.id">{{ x.nombre }}</option> }</select></app-campo>
          <app-campo para="r-mot" etiqueta="Motivo" ayuda="Ausencia, excusa o conflicto de interés." [error]="reemplazo.campos()['motivo']"><textarea id="r-mot" name="motivo" maxlength="300" [(ngModel)]="motivo"></textarea></app-campo>
          <app-campo para="r-doc" etiqueta="Documento que lo dispone" [error]="reemplazo.campos()['documento']"><input id="r-doc" name="documento" maxlength="100" [(ngModel)]="documento" /></app-campo>
        }
        <ng-container pie>
          <button type="button" class="btn btn-secundario" (click)="sale.set(null)">Cancelar</button>
          <button type="button" class="btn btn-primario" [disabled]="reemplazo.enviando()" (click)="reemplazar(c)">Reemplazar</button>
        </ng-container>
      </app-dialogo>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .falta { margin-bottom: var(--e5); }
    .falta ul { margin: 4px 0 0; padding-left: 18px; }
    .tres { display: grid; grid-template-columns: 2fr 2fr 170px; gap: var(--e4); }
    .integrantes { padding-inline: var(--e5); }
    .integrantes > li { display: flex; justify-content: space-between; align-items: center; gap: var(--e3); }
    .resolucion { margin-block: var(--e3) var(--e5); }
    .normal { font-weight: 400; }
    @media (max-width: 767px) { .tres { grid-template-columns: minmax(0, 1fr); } }
  `,
})
export class PaginaComision {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiComision);
  private readonly mensajes = inject(Mensajes);
  protected readonly consulta = new Consulta(() => this.api.obtener(this.id()));
  protected readonly envio = new Envio();
  protected readonly reemplazo = new Envio();
  /** Sin comisión registrada se empieza por el formulario. */
  protected readonly editando = linkedSignal(() => !!this.consulta.datos()?.corregible && !this.consulta.datos()?.resolucion);
  protected readonly activos = computed(() => (this.consulta.datos()?.integrantes ?? []).filter((i) => !i.hasta));
  protected readonly anteriores = computed(() => (this.consulta.datos()?.integrantes ?? []).filter((i) => i.hasta));
  protected readonly disponibles = computed(() => (this.consulta.datos()?.candidatos ?? []).filter((p) => !this.activos().some((i) => i.idUsuario === p.id)));
  protected readonly puestos = signal<Puesto[]>([]);
  protected readonly sale = signal<IntegranteDeComision | null>(null);
  private enviados: Puesto[] = [];
  protected organo = 'Consejo Directivo';
  protected numero = '';
  protected fecha: string | null = null;
  protected entra: number | null = null;
  protected motivo = '';
  protected documento = '';

  constructor() {
    effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); });
    effect(() => {
      const c = this.consulta.datos();
      if (c) untracked(() => this.llenar(c));
    });
  }

  protected cargoDe(c: Comision, i: IntegranteDeComision): string { return c.cargos.find((k) => k.id === i.idCargo)?.nombre ?? ''; }
  protected errorDe(p: Puesto): string | undefined {
    const n = this.enviados.indexOf(p);
    return n < 0 ? undefined : this.envio.campos()[`integrantes[${n}]`];
  }
  protected editar(c: Comision): void { this.llenar(c); this.editando.set(true); }
  protected cancelar(): void { this.envio.limpiar(); this.editando.set(false); }

  protected guardar(c: Comision): void {
    this.enviados = this.puestos().filter((p) => p.idUsuario !== null);
    const integrantes = this.enviados.map((p) => ({ idCargo: p.cargo.id, idUsuario: p.idUsuario! }));
    void this.envio.hacer(this.api.registrar(c.idConvocatoria, { resolucion: { organo: this.organo, numero: this.numero, fecha: this.fecha || null }, integrantes }), (r) => {
      this.consulta.datos.set(r);
      this.mensajes.exito('Comisión guardada.');
    });
  }

  protected abrir(i: IntegranteDeComision): void {
    this.reemplazo.limpiar();
    this.entra = null;
    this.motivo = '';
    this.documento = '';
    this.sale.set(i);
  }
  protected reemplazar(c: Comision): void {
    void this.reemplazo.hacer(this.api.reemplazar(c.idConvocatoria, { idIntegrante: this.sale()!.id, idUsuario: this.entra, motivo: this.motivo, documento: this.documento }), (r) => {
      this.sale.set(null);
      this.consulta.datos.set(r);
      this.mensajes.exito('Integrante reemplazado.');
    });
  }

  /** Un puesto por cada persona que pide la composición del reglamento. */
  private llenar(c: Comision): void {
    this.envio.limpiar();
    if (c.resolucion) { this.organo = c.resolucion.organo; this.numero = c.resolucion.numero; this.fecha = c.resolucion.fecha; }
    this.puestos.set(c.cargos.flatMap((cargo) => {
      const suyos = c.integrantes.filter((i) => i.idCargo === cargo.id && !i.hasta);
      return Array.from({ length: cargo.cantidad }, (_, n) => ({ cargo, idUsuario: suyos[n]?.idUsuario ?? null }));
    }));
  }
}
