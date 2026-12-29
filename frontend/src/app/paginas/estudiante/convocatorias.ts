import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Consulta } from '../../api/consulta';
import { ApiConvocatorias } from '../../api/convocatorias';
import type { EtapaConvocatoria, ResumenConvocatoria } from '../../api/tipos';
import { Espera } from '../../ui/espera';
import { Insignia } from '../../ui/insignia';
import { restante } from '../../ui/plazos';

const sinTildes = (t: string): string => t.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();

/** Convocatorias publicadas de todas las carreras (CU-15; RF-010). */
@Component({
  selector: 'app-convocatorias-publicadas',
  imports: [FormsModule, RouterLink, DatePipe, Insignia, Espera],
  template: `
    <div class="encabezado-vista"><div><h1>Convocatorias</h1></div></div>
    @if (consulta.datos(); as todas) {
      @if (todas.length) {
        <div class="pila contenido-max">
          <div class="hoja solo-filtros">
            <div class="filtros" role="group" aria-label="Filtros">
              <div class="campo busqueda"><label for="f-busqueda">Asignatura</label><input id="f-busqueda" type="search" [ngModel]="busqueda()" (ngModelChange)="busqueda.set($event)" /></div>
              <div class="campo"><label for="f-carrera">Carrera</label>
                <select id="f-carrera" [ngModel]="carrera()" (ngModelChange)="carrera.set($event)"><option [ngValue]="0">Todas</option>@for (c of carreras(); track c[0]) { <option [ngValue]="c[0]">{{ c[1] }}</option> }</select></div>
              <div class="campo"><label for="f-estado">Estado</label>
                <select id="f-estado" [ngModel]="etapa()" (ngModelChange)="etapa.set($event)">
                  <option value="">Todos</option><option value="INSCRIPCION_ABIERTA">Inscripción abierta</option><option value="PUBLICADA">Publicada</option>
                  <option value="INSCRIPCION_CERRADA">Inscripción cerrada</option><option value="RESULTADOS_PUBLICADOS">Resultados publicados</option>
                </select></div>
              @if (busqueda() || carrera() || etapa()) { <button type="button" class="btn btn-texto" (click)="limpiar()">Limpiar</button> }
            </div>
          </div>

          @for (g of grupos(); track g.titulo) {
            <section class="pila-8" [attr.aria-label]="g.titulo">
              <h2>{{ g.titulo }}</h2>
              @for (c of g.lista; track c.id) {
                <article class="hoja vigente" [class.abierta]="c.etapa === 'INSCRIPCION_ABIERTA'">
                  <div class="cuerpo">
                    <h3><a [routerLink]="ruta(c)">{{ c.nombre }}</a></h3>
                    <p class="texto-sec">{{ c.carrera }} · Período {{ c.periodo }}</p>
                    <ul class="asignaturas" aria-label="Asignaturas">
                      @for (a of c.asignaturas; track a.nombre) { <li><span class="fuerte">{{ a.nombre }}</span><span class="texto-sec">{{ a.cupos }} {{ a.cupos === 1 ? 'cupo' : 'cupos' }}</span></li> }
                    </ul>
                  </div>
                  <div class="plazo">
                    <app-insignia [clave]="'convocatoria.' + c.etapa" />
                    <dl><div><dt>Inicio</dt><dd>{{ c.inscripcionDesde | date: 'dd/MM/yyyy' }}</dd></div><div><dt>Cierre</dt><dd>{{ c.inscripcionHasta | date: 'dd/MM/yyyy' }}</dd></div></dl>
                    @if (c.etapa === 'INSCRIPCION_ABIERTA') { <p class="fuerte restante">{{ restante(c.inscripcionHasta!) }}</p> }
                    <a class="btn" [class.btn-primario]="c.etapa === 'INSCRIPCION_ABIERTA'" [class.btn-secundario]="c.etapa !== 'INSCRIPCION_ABIERTA'" [routerLink]="ruta(c)" [attr.aria-label]="'Ver ' + c.nombre + ', ' + c.carrera">Ver detalle</a>
                  </div>
                </article>
              }
            </section>
          }

          @if (cerradas().length) {
            <section class="pila-8" aria-labelledby="t-cer">
              <h2 id="t-cer">Inscripción cerrada</h2>
              <div class="hoja"><div class="tabla-contenedor">
                <table class="tabla tabla-tarjetas"><caption class="sr-only">Convocatorias con la inscripción cerrada</caption>
                  <thead><tr><th scope="col">Convocatoria</th><th scope="col">Asignaturas</th><th scope="col">Cierre</th><th scope="col">Estado</th></tr></thead>
                  <tbody>
                    @for (c of cerradas(); track c.id) {
                      <tr>
                        <td><div><a [routerLink]="ruta(c)">{{ c.nombre }}</a><span class="sub">{{ c.carrera }}</span></div></td>
                        <td data-etiqueta="Asignaturas">{{ nombres(c) }}</td>
                        <td data-etiqueta="Cierre">{{ c.inscripcionHasta | date: 'dd/MM/yyyy' }}</td>
                        <td data-etiqueta="Estado"><app-insignia [clave]="'convocatoria.' + c.etapa" /></td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div></div>
            </section>
          }
          @if (!filtradas().length) { <div class="vacio"><p>Ninguna convocatoria coincide con los filtros.</p></div> }
        </div>
      } @else { <div class="vacio"><p>Aún no hay convocatorias publicadas.</p></div> }
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .solo-filtros > .filtros { border-bottom: none; }
    .vigente { display: grid; grid-template-columns: minmax(0, 1fr) 232px; }
    .abierta { border-left: 4px solid var(--verde-600); }
    .cuerpo { padding: var(--e5) var(--hoja); display: flex; flex-direction: column; gap: 4px; }
    .asignaturas { list-style: none; margin: 12px 0 0; padding: 0; display: flex; flex-direction: column; font-size: var(--t-dato); }
    .asignaturas li { display: flex; justify-content: space-between; gap: 16px; padding: 7px 0; border-top: 1px solid var(--neutro-100); }
    .plazo { padding: var(--e5) var(--hoja); border-left: var(--borde); display: flex; flex-direction: column; align-items: flex-start; gap: 10px; }
    .plazo dl { margin: 0; width: 100%; font-size: var(--t-dato); }
    .plazo dl div { display: flex; justify-content: space-between; gap: 12px; }
    .plazo dt { color: var(--neutro-600); }
    .plazo dd { margin: 0; font-weight: 600; font-variant-numeric: tabular-nums; }
    .plazo .btn { width: 100%; margin-top: auto; }
    .restante { color: var(--verde-800); font-size: var(--t-dato); }
    @media (max-width: 767px) { .vigente { grid-template-columns: minmax(0, 1fr); } .plazo { border-left: none; border-top: var(--borde); } }
  `,
})
export class ConvocatoriasPublicadas {
  private readonly api = inject(ApiConvocatorias);
  protected readonly restante = restante;
  protected readonly consulta = new Consulta(() => this.api.listar());
  protected readonly busqueda = signal('');
  protected readonly carrera = signal(0);
  protected readonly etapa = signal<EtapaConvocatoria | ''>('');
  protected readonly carreras = computed(() => [...new Map(this.consulta.datos()?.map((c) => [c.idCarrera, c.carrera]))]);
  protected readonly filtradas = computed(() => {
    const texto = sinTildes(this.busqueda().trim());
    return (this.consulta.datos() ?? []).filter((c) => (!this.carrera() || c.idCarrera === this.carrera()) && (!this.etapa() || c.etapa === this.etapa())
      && (!texto || c.asignaturas.some((a) => sinTildes(a.nombre).includes(texto))));
  });
  /** Primero, las que cierran antes. */
  protected readonly grupos = computed(() => [
    { titulo: 'Inscripción abierta', lista: this.de('INSCRIPCION_ABIERTA').sort((a, b) => a.inscripcionHasta!.localeCompare(b.inscripcionHasta!)) },
    { titulo: 'Próxima inscripción', lista: this.de('PUBLICADA').sort((a, b) => a.inscripcionDesde!.localeCompare(b.inscripcionDesde!)) },
  ].filter((g) => g.lista.length));
  protected readonly cerradas = computed(() => [...this.de('INSCRIPCION_CERRADA'), ...this.de('RESULTADOS_PUBLICADOS')]);

  constructor() { this.consulta.cargar(); }

  private de(etapa: EtapaConvocatoria): ResumenConvocatoria[] { return this.filtradas().filter((c) => c.etapa === etapa); }
  protected ruta(c: ResumenConvocatoria): (string | number)[] { return ['/estudiante/convocatorias', c.id]; }
  protected nombres(c: ResumenConvocatoria): string { return c.asignaturas.map((a) => a.nombre).join(', '); }
  protected limpiar(): void { this.busqueda.set(''); this.carrera.set(0); this.etapa.set(''); }
}
