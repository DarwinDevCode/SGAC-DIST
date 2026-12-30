import { DatePipe, DecimalPipe } from '@angular/common';
import { afterRenderEffect, Component, computed, effect, ElementRef, inject, input, signal, untracked, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta, Envio } from '../../api/consulta';
import type { CambioDeDocentePosible } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';
import { CierreDeAyudantia } from '../cierre/cierre';
import { ActividadesDeAyudantia } from '../seguimiento/actividades';
import { Horas } from '../seguimiento/horas';
import { PeriodosDeInformes } from '../seguimiento/periodos';
import { PlanificacionSemanal } from '../seguimiento/planificacion';
import { ReporteDeHoras } from './reporte-de-horas';

/** La primera se abre sin indicarla en la dirección. */
const SEGUIMIENTO = [{ clave: 'actividades', texto: 'Actividades' }, { clave: 'planificacion', texto: 'Planificación' }, { clave: 'informes', texto: 'Informes' }, { clave: 'horas', texto: 'Horas' }, { clave: 'datos', texto: 'Datos' }, { clave: 'cierre', texto: 'Cierre' }];
const SUPERVISION = [{ clave: 'datos', texto: 'Datos' }, { clave: 'cierre', texto: 'Cierre' }];

/** Una ayudantía. El coordinador y el Decano ven sus datos y su cierre, y el coordinador puede cambiar al docente (CU-33; RF-062); el ayudante y su docente llevan además el seguimiento. */
@Component({
  selector: 'app-ayudantia',
  imports: [FormsModule, RouterLink, DatePipe, DecimalPipe, Campo, Dialogo, ErrorEnvio, Espera, Icono, Insignia, ActividadesDeAyudantia, CierreDeAyudantia, Horas, PeriodosDeInformes, PlanificacionSemanal, ReporteDeHoras],
  template: `
    @if (consulta.datos(); as a) {
      <nav class="migas" aria-label="Ubicación"><a [routerLink]="lista">{{ propia ? 'Mis ayudantías' : seguimiento ? 'Mis ayudantes' : 'Ayudantías' }}</a> / <span aria-current="page">{{ propia ? a.asignatura : a.estudiante }}</span></nav>
      <div class="encabezado-vista">
        <div>
          <div class="titulo-estado"><h1>{{ propia ? a.asignatura : a.estudiante }}</h1><app-insignia [clave]="'ayudantia.' + a.estado" /></div>
          <p class="subtitulo">{{ propia ? a.periodo : a.asignatura + ' · ' + a.periodo }}</p>
        </div>
        <app-reporte-de-horas [ayudantia]="a" />
      </div>
      @if (a.resultadoCorregido) { <div class="franja tono-aviso"><app-icono nombre="triangle-alert" /><p>El resultado del concurso se corrigió después de la designación y {{ a.estudiante }} ya no es ganador.</p></div> }
      <nav #pestanas class="pestanas" aria-label="Secciones de la ayudantía">
        @for (v of vistas; track v.clave) { <a routerLink="." [queryParams]="{ ver: $first ? null : v.clave }" [class.activa]="vista() === v.clave" [attr.aria-current]="vista() === v.clave ? 'page' : null">{{ v.texto }}</a> }
      </nav>
      @switch (vista()) {
        @case ('cierre') { <app-cierre [ayudantia]="a.id" [enlaza]="!seguimiento" (cambio)="consulta.cargar()" /> }
        @case ('planificacion') { <app-planificacion [ayudantia]="a.id" /> }
        @case ('informes') { <app-periodos-de-informe [ayudantia]="a.id" [ruta]="lista" [propia]="propia" /> }
        @case ('horas') { <app-horas [ayudantia]="a.id" /> }
        @case ('datos') {
      <div class="rejilla-mitades">
        <section class="seccion pila" aria-labelledby="t-des">
          <h2 id="t-des">Designación</h2>
          <dl class="datos renglones">
            <dt>Modalidad</dt><dd>{{ a.modalidad }}</dd>
            <dt>Horas semanales</dt><dd>{{ a.horasSemanales | number: '1.0-1' }} h</dd>
            <dt>Inicio</dt><dd>{{ a.fechaInicio | date: 'dd/MM/yyyy' }}</dd>
            <dt>Fin del período</dt><dd>{{ a.periodoHasta | date: 'dd/MM/yyyy' }}</dd>
            <dt>Carrera</dt><dd>{{ a.carrera }}</dd>
            <dt>Convocatoria</dt><dd>{{ a.convocatoria }}</dd>
            @if (!propia) { <dt>Correo</dt><dd class="correo">{{ a.correo }}</dd> }
            <dt>Designada por</dt><dd>{{ a.designadaPor }}, {{ a.designadaEn | date: 'dd/MM/yyyy' : '-0500' }}</dd>
          </dl>
        </section>
        <section class="hoja" aria-labelledby="t-doc">
          <div class="hoja-cab"><h2 id="t-doc">Docente responsable</h2>@if (a.cambio) { <button type="button" class="btn btn-secundario btn-pequeno" (click)="abrir(a.cambio)">Cambiar docente</button> }</div>
          <ul class="lista">
            @for (x of a.docentes; track x.desde) {
              <li><div class="crece"><p class="fuerte">{{ x.nombre }}</p>
                <p class="texto-sec pequeno">Desde el {{ x.desde | date: 'dd/MM/yyyy' }}@if (x.hasta) { hasta el {{ ultimoDia(x.hasta) | date: 'dd/MM/yyyy' }} }</p>
                @if (x.motivo) { <p>{{ x.motivo }}</p> }</div></li>
            }
          </ul>
        </section>
      </div>
        }
        @default { <app-actividades [ayudantia]="a.id" [ruta]="lista" [registra]="propia && a.estado === 'ACTIVA'" /> }
      }
      <app-dialogo titulo="Cambiar docente responsable" [abierto]="!!cambio()" (cerrar)="cambio.set(null)">
        <app-error-envio [error]="envio.error()" />
        @if (cambio(); as c) {
          <p>Lo que esté pendiente de revisión pasará al nuevo docente. Las revisiones hechas no cambian.</p>
          <app-campo para="c-doc" etiqueta="Nuevo docente" [error]="envio.campos()['idDocente']">
            <select id="c-doc" name="docente" [(ngModel)]="idDocente"><option [ngValue]="null">Elige a un docente</option>@for (x of c.docentes; track x.id) { <option [ngValue]="x.id">{{ x.nombre }}</option> }</select></app-campo>
          <app-campo para="c-des" etiqueta="Desde" [error]="envio.campos()['desde']"><input id="c-des" name="desde" type="date" [min]="c.desde" [max]="c.hasta" [(ngModel)]="desde" /></app-campo>
          <app-campo para="c-mot" etiqueta="Motivo" [error]="envio.campos()['motivo']"><textarea id="c-mot" name="motivo" maxlength="300" [(ngModel)]="motivo"></textarea></app-campo>
        }
        <ng-container pie>
          <button type="button" class="btn btn-secundario" (click)="cambio.set(null)">Cancelar</button>
          <button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="cambiar(a.id)">Cambiar docente</button>
        </ng-container>
      </app-dialogo>
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Ayudantía no disponible</h1></div></div>
      <div class="vacio"><p>Esta ayudantía no existe o no puedes verla.</p><a class="btn btn-secundario" [routerLink]="lista">Ver ayudantías</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `app-actividades, app-cierre, app-horas, app-periodos-de-informe, app-planificacion { display: block; } .pestanas { margin-bottom: var(--e4); } .correo { overflow-wrap: anywhere; } .franja { margin-bottom: var(--e4); }`,
})
export class PaginaAyudantia {
  readonly id = input('', { transform: textoDeRuta });
  readonly ver = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiAyudantias);
  private readonly mensajes = inject(Mensajes);
  private readonly seccion = inject(Router).url.split('/')[1];
  protected readonly propia = this.seccion === 'estudiante';
  protected readonly seguimiento = this.propia || this.seccion === 'docente';
  protected readonly vistas = this.seguimiento ? SEGUIMIENTO : SUPERVISION;
  protected readonly vista = computed(() => (this.vistas.find((v) => v.clave === this.ver()) ?? this.vistas[0]).clave);
  protected readonly lista = `/${this.seccion}/ayudantias`;
  protected readonly consulta = new Consulta(() => this.api.obtener(this.id()));
  protected readonly cambio = signal<CambioDeDocentePosible | null>(null);
  protected readonly envio = new Envio();
  protected idDocente: number | null = null;
  protected desde = '';
  protected motivo = '';
  private readonly hoy = computed(() => new Intl.DateTimeFormat('sv', { timeZone: 'America/Guayaquil' }).format());

  private readonly pestanas = viewChild<ElementRef<HTMLElement>>('pestanas');

  constructor() {
    effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); });
    // En pantallas angostas las pestañas se desplazan: muestra la que está abierta
    afterRenderEffect(() => { if (this.vista()) this.pestanas()?.nativeElement.querySelector('.activa')?.scrollIntoView?.({ block: 'nearest', inline: 'nearest' }); });
  }

  protected abrir(c: CambioDeDocentePosible): void {
    this.envio.limpiar();
    this.idDocente = null;
    this.desde = this.hoy() > c.desde ? this.hoy() : c.desde;
    this.motivo = '';
    this.cambio.set(c);
  }

  protected cambiar(id: number): void {
    void this.envio.hacer(this.api.cambiarDocente(id, { idDocente: this.idDocente, desde: this.desde || null, motivo: this.motivo }), (a) => {
      this.cambio.set(null);
      this.consulta.datos.set(a);
      this.mensajes.exito('Docente responsable cambiado.');
    });
  }

  /** La API guarda el primer día del siguiente responsable. */
  protected ultimoDia(hasta: string): string { return new Date(Date.parse(hasta) - 86_400_000).toISOString().slice(0, 10); }
}
