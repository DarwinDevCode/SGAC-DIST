import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Consulta } from '../../api/consulta';
import { ApiConvocatorias } from '../../api/convocatorias';
import type { EtapaConvocatoria, ResumenConvocatoria } from '../../api/tipos';
import { Espera } from '../../ui/espera';
import { defEstado } from '../../ui/estados';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';

const ETAPAS: EtapaConvocatoria[] = ['BORRADOR', 'PUBLICADA', 'INSCRIPCION_ABIERTA', 'INSCRIPCION_CERRADA', 'RESULTADOS_PUBLICADOS'];

/** Convocatorias de la carrera del coordinador (CU-13; RF-009). El Decano consulta las de su facultad. */
@Component({
  selector: 'app-convocatorias',
  imports: [FormsModule, RouterLink, DatePipe, Insignia, Icono, Espera],
  template: `
    <div class="encabezado-vista">
      <div><h1>Convocatorias</h1></div>
      @if (coordina) { <a class="btn btn-primario" [routerLink]="[lista, 'nueva']"><app-icono nombre="plus" />Nueva convocatoria</a> }
    </div>
    @if (consulta.datos(); as todas) {
      @if (todas.length) {
        <div class="hoja">
          <div class="barra">
            <div class="segmentos" role="group" aria-label="Estado">
              <button type="button" [attr.aria-pressed]="!etapa()" (click)="etapa.set('')">Todas <span class="n">{{ delPeriodo().length }}</span></button>
              @for (e of etapas(); track e.id) {
                <button type="button" [attr.aria-pressed]="etapa() === e.id" (click)="etapa.set(e.id)">{{ e.texto }} <span class="n">{{ e.cuantas }}</span></button>
              }
            </div>
            <div class="periodo"><label for="f-per">Período</label>
              <select id="f-per" class="celda" [ngModel]="periodo()" (ngModelChange)="periodo.set($event)"><option [ngValue]="0">Todos</option>@for (p of periodos(); track p[0]) { <option [ngValue]="p[0]">{{ p[1] }}</option> }</select></div>
          </div>
          @if (filtradas().length) {
            <div class="tabla-contenedor">
              <table class="tabla tabla-tarjetas">
                <caption class="sr-only">Convocatorias</caption>
                <thead><tr><th scope="col">Convocatoria</th><th scope="col">Estado</th><th scope="col">Inscripción</th><th scope="col" class="num">Asignaturas</th><th scope="col" class="acciones"><span class="sr-only">Acciones</span></th></tr></thead>
                <tbody>
                  @for (c of filtradas(); track c.id) {
                    <tr>
                      <td><div><a [routerLink]="ruta(c)">{{ c.nombre }}</a><span class="sub">{{ coordina ? '' : c.carrera + ' · ' }}{{ c.tipo === 'ORDINARIA' ? 'Ordinaria' : 'Extraordinaria' }} · {{ c.periodo }}</span></div></td>
                      <td data-etiqueta="Estado"><app-insignia [clave]="'convocatoria.' + c.etapa" /></td>
                      <td data-etiqueta="Inscripción">@if (c.inscripcionDesde && c.inscripcionHasta) { <div>{{ c.inscripcionDesde | date: 'dd/MM/yyyy' }}<span class="sub">al {{ c.inscripcionHasta | date: 'dd/MM/yyyy' }}</span></div> } @else { <span class="texto-sec">Sin fechas</span> }</td>
                      <td data-etiqueta="Asignaturas" class="num">{{ c.asignaturas.length }}</td>
                      <td class="acciones"><a class="btn btn-secundario btn-pequeno" [routerLink]="ruta(c)" [attr.aria-label]="(c.etapa === 'BORRADOR' ? 'Editar ' : 'Ver ') + c.nombre">{{ c.etapa === 'BORRADOR' ? 'Editar' : 'Ver' }}</a></td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          } @else {
            <div class="vacio"><p>Ninguna convocatoria coincide con los filtros.</p><button type="button" class="btn btn-secundario" (click)="etapa.set(''); periodo.set(0)">Limpiar filtros</button></div>
          }
        </div>
      } @else { <div class="vacio"><p>Aún no hay convocatorias.</p></div> }
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .barra { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 10px var(--e5); padding: 14px var(--hoja); border-bottom: var(--borde); }
    .periodo { display: flex; align-items: center; gap: 8px; font-size: var(--t-nota); color: var(--neutro-600); }
    .periodo .celda { width: auto; min-height: 36px; padding-block: 6px; font-size: var(--t-dato); }
    @media (max-width: 767px) { .periodo { flex: 1 1 100%; } .periodo .celda { flex: 1; min-height: 44px; font-size: 16px; } }
  `,
})
export class Convocatorias {
  private readonly api = inject(ApiConvocatorias);
  protected readonly lista = `/${inject(Router).url.split('/')[1]}/convocatorias`;
  protected readonly coordina = this.lista.startsWith('/coordinador/');
  protected readonly consulta = new Consulta(() => this.api.listar());
  protected readonly etapa = signal<EtapaConvocatoria | ''>('');
  protected readonly periodo = signal(0);
  protected readonly periodos = computed(() => [...new Map(this.consulta.datos()?.map((c) => [c.idPeriodo, c.periodo]))]);
  protected readonly delPeriodo = computed(() => (this.consulta.datos() ?? []).filter((c) => !this.periodo() || c.idPeriodo === this.periodo()));
  protected readonly etapas = computed(() => ETAPAS
    .map((id) => ({ id, texto: defEstado(`convocatoria.${id}`).etiqueta, cuantas: this.delPeriodo().filter((c) => c.etapa === id).length }))
    .filter((e) => e.cuantas || e.id === this.etapa()));
  protected readonly filtradas = computed(() => this.delPeriodo().filter((c) => !this.etapa() || c.etapa === this.etapa()));

  constructor() { this.consulta.cargar(); }

  protected ruta(c: ResumenConvocatoria): (string | number)[] {
    return [this.lista, c.id, ...(c.etapa === 'BORRADOR' ? ['editar'] : [])];
  }
}
