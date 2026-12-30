import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, linkedSignal, signal, untracked } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta, Envio } from '../../api/consulta';
import type { ResolucionPorRegistrar, SituacionDeCertificado } from '../../api/tipos';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Mensajes } from '../../ui/mensajes';
import { Paginacion } from '../../ui/paginacion';
import { textoDeRuta } from '../../ui/parametro';
import { DatosDeResolucion, SIN_RESOLUCION, oNada } from './resolucion';

const VISTAS: { clave: SituacionDeCertificado; texto: string; vacio: string }[] = [
  { clave: 'POR_AUTORIZAR', texto: 'Por autorizar', vacio: 'No hay certificados por autorizar.' },
  { clave: 'AUTORIZADO', texto: 'Autorizados', vacio: 'No hay certificados autorizados que falten por emitir.' },
  { clave: 'EMITIDO', texto: 'Emitidos', vacio: 'Aún no se ha emitido ningún certificado.' },
];

/** Certificados de la facultad. El Decano autoriza uno o varios a la vez (CU-43; RF-038). */
@Component({
  selector: 'app-certificados',
  imports: [RouterLink, DatePipe, DecimalPipe, Dialogo, ErrorEnvio, Espera, Paginacion, DatosDeResolucion],
  template: `
    <div class="encabezado-vista"><div><h1>Certificados</h1></div></div>
    <div class="hoja">
      <div class="segmentos" role="group" aria-label="Situación">
        @for (v of vistas; track v.clave) { <button type="button" [attr.aria-pressed]="vista().clave === v.clave" (click)="ver(v.clave)">{{ v.texto }}</button> }
      </div>
      @if (consulta.datos(); as d) {
        @if (d.total) {
          @if (porAutorizar()) {
            <div class="hoja-cab">
              <label class="opcion"><input type="checkbox" [checked]="elegidas().length === d.contenido.length" [indeterminate]="elegidas().length > 0 && elegidas().length < d.contenido.length" (change)="todas()" />Elegir todos</label>
              <button type="button" class="btn btn-primario" [disabled]="!elegidas().length" (click)="abrir()">{{ elegidas().length ? 'Autorizar ' + elegidas().length : 'Autorizar' }}</button>
            </div>
          }
          <div class="tabla-contenedor" [attr.aria-busy]="consulta.cargando()">
            <table class="tabla tabla-tarjetas">
              <caption class="sr-only">Certificados {{ vista().texto.toLowerCase() }}</caption>
              <thead><tr>@if (porAutorizar()) { <th scope="col"><span class="sr-only">Elegir</span></th> }<th scope="col">Ayudante</th><th scope="col">Asignatura</th><th scope="col" class="num">Horas validadas</th>
                <th scope="col">{{ porAutorizar() ? 'Informe final' : vista().clave === 'AUTORIZADO' ? 'Autorizado' : 'Emitido' }}</th></tr></thead>
              <tbody>
                @for (a of d.contenido; track a.idAyudantia) {
                  <tr>
                    @if (porAutorizar()) { <td class="elegir"><label class="opcion"><input type="checkbox" [checked]="elegidas().includes(a.idAyudantia)" (change)="elegir(a.idAyudantia)" [attr.aria-label]="'Elegir a ' + a.estudiante" /></label></td> }
                    <th scope="row"><a [routerLink]="['/decano/ayudantias', a.idAyudantia]" [queryParams]="{ ver: 'cierre' }">{{ a.estudiante }}</a><span class="sub">{{ a.carrera }}</span></th>
                    <td data-etiqueta="Asignatura"><div>{{ a.asignatura }}<span class="sub">{{ a.periodo }}</span></div></td>
                    <td data-etiqueta="Horas validadas" class="num"><div>{{ a.horas | number: '1.0-2' }}@if (a.actividadesSinAprobar) { <span class="sub">{{ a.actividadesSinAprobar }} sin aprobar</span> }</div></td>
                    @if (porAutorizar()) { <td data-etiqueta="Informe final"><div>Favorable, {{ a.docente }}@if (a.comentario) { <span class="sub comentario">{{ a.comentario }}</span> }</div></td> }
                    @else { <td [attr.data-etiqueta]="vista().clave === 'AUTORIZADO' ? 'Autorizado' : 'Emitido'">{{ (a.emitidoEn ?? a.autorizadoEn) | date: 'dd/MM/yyyy' : '-0500' }}</td> }
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <app-paginacion [de]="d" (ir)="ir($event)" />
        } @else { <div class="vacio"><p>{{ vista().vacio }}</p></div> }
      } @else { <app-espera [consulta]="consulta" /> }
    </div>
    <app-dialogo titulo="Autorizar certificados" [abierto]="autorizando()" (cerrar)="autorizando.set(false)">
      @if (autorizando()) {
        <app-error-envio [error]="envio.error()" />
        <p>{{ elegidas().length === 1 ? 'Se autorizará un certificado' : 'Se autorizarán ' + elegidas().length + ' certificados' }}. Desde entonces el informe final no cambia.</p>
        <app-datos-resolucion [(valor)]="resolucion" [errores]="envio.campos()" [opcional]="true" />
      }
      <ng-container pie><button type="button" class="btn btn-secundario" (click)="autorizando.set(false)">Cancelar</button><button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="autorizar()">Autorizar</button></ng-container>
    </app-dialogo>
  `,
  styles: `.elegir { width: 44px; } .comentario { display: -webkit-box; -webkit-line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden; max-width: 46ch; }`,
})
export class Certificados {
  readonly situacion = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiAyudantias);
  private readonly router = inject(Router);
  private readonly mensajes = inject(Mensajes);
  protected readonly vistas = VISTAS;
  protected readonly vista = computed(() => VISTAS.find((v) => v.clave === this.situacion()) ?? VISTAS[0]);
  protected readonly porAutorizar = computed(() => this.vista() === VISTAS[0]);
  private readonly pagina = signal(0);
  protected readonly consulta = new Consulta(() => this.api.certificados({ situacion: this.vista().clave, pagina: this.pagina() }));
  protected readonly envio = new Envio();
  protected readonly autorizando = signal(false);
  protected readonly resolucion = signal<ResolucionPorRegistrar>(SIN_RESOLUCION);
  private readonly visibles = computed(() => this.consulta.datos()?.contenido ?? []);
  /** Solo los de la página que se ve. */
  protected readonly elegidas = linkedSignal<unknown, number[]>({ source: this.visibles, computation: () => [] });

  constructor() { effect(() => { this.vista(); untracked(() => { this.consulta.datos.set(undefined); this.ir(0); }); }); }

  protected ver(clave: SituacionDeCertificado): void { void this.router.navigate([], { queryParams: { situacion: clave === 'POR_AUTORIZAR' ? null : clave }, replaceUrl: true }); }
  protected ir(pagina: number): void { this.pagina.set(pagina); this.consulta.cargar(); }
  protected elegir(id: number): void { this.elegidas.update((e) => (e.includes(id) ? e.filter((x) => x !== id) : [...e, id])); }
  protected todas(): void { this.elegidas.update((e) => (e.length === this.visibles().length ? [] : this.visibles().map((a) => a.idAyudantia))); }
  protected abrir(): void { this.envio.limpiar(); this.resolucion.set(SIN_RESOLUCION); this.autorizando.set(true); }

  protected autorizar(): void {
    const ayudantias = this.elegidas();
    void this.envio.hacer(this.api.autorizar({ ayudantias, resolucion: oNada(this.resolucion()) }), () => {
      this.autorizando.set(false);
      this.mensajes.exito(ayudantias.length === 1 ? 'Certificado autorizado.' : `${ayudantias.length} certificados autorizados.`);
      this.ir(0);
    });
  }
}
