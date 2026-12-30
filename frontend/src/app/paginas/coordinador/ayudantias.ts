import { DecimalPipe } from '@angular/common';
import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Catalogos } from '../../api/catalogos';
import { Consulta } from '../../api/consulta';
import type { EstadoAyudantia } from '../../api/tipos';
import { Espera } from '../../ui/espera';
import { defEstado } from '../../ui/estados';
import { Insignia } from '../../ui/insignia';
import { Paginacion } from '../../ui/paginacion';
import { textoDeRuta } from '../../ui/parametro';

const ESTADOS: EstadoAyudantia[] = ['ACTIVA', 'FINALIZADA', 'FINALIZADA_ANTICIPADA', 'TERMINADA_PERDIDA'];
const VACIO = { periodo: null, estado: null, buscar: null, pagina: null };

/** Ayudantías de la carrera, o de la facultad para el Decano, y ganadores que faltan por designar (CU-31). Los filtros van en la dirección, igual que en las postulaciones. */
@Component({
  selector: 'app-ayudantias',
  imports: [FormsModule, RouterLink, DecimalPipe, Insignia, Espera, Paginacion],
  template: `
    <div class="encabezado-vista"><div><h1>Ayudantías</h1></div></div>
    <div class="hoja">
      @if (coordina) { <div class="segmentos" role="group" aria-label="Ayudantías">
        <button type="button" [attr.aria-pressed]="!pendientes()" (click)="filtrar({ vista: null, periodo: null, estado: null })">Designadas</button>
        <button type="button" [attr.aria-pressed]="pendientes()" (click)="filtrar({ vista: 'por-designar', periodo: null, estado: null })">Por designar@if (faltan()) { ({{ faltan() }}) }</button>
      </div> }
      <div class="filtros" role="group" aria-label="Filtros">
        <div class="campo busqueda"><label for="f-b">Estudiante</label><input id="f-b" type="search" [ngModel]="texto()" (ngModelChange)="escribir($event)" /></div>
        @if (!pendientes()) {
          <div class="campo"><label for="f-p">Período</label>
            <select id="f-p" [ngModel]="periodo()" (ngModelChange)="filtrar({ periodo: $event })"><option value="">Todos</option>@for (p of periodos.datos() ?? []; track p.id) { <option [value]="p.id">{{ p.nombre }}</option> }</select></div>
          <div class="campo"><label for="f-e">Estado</label>
            <select id="f-e" [ngModel]="estado()" (ngModelChange)="filtrar({ estado: $event })"><option value="">Todos</option>@for (e of estados; track e) { <option [value]="e">{{ etiqueta(e) }}</option> }</select></div>
        }
      </div>
      @if (pendientes()) {
        @if (porDesignar.datos(); as d) {
          @if (d.contenido.length) {
            <div class="tabla-contenedor" [attr.aria-busy]="porDesignar.cargando()">
              <table class="tabla tabla-tarjetas">
                <caption class="sr-only">Ganadores por designar</caption>
                <thead><tr><th scope="col">Estudiante</th><th scope="col">Asignatura</th><th scope="col" class="num">Puntaje</th><th scope="col"><span class="sr-only">Acción</span></th></tr></thead>
                <tbody>
                  @for (p of d.contenido; track p.idPostulacion) {
                    <tr>
                      <th scope="row">{{ p.estudiante }}</th>
                      <td data-etiqueta="Asignatura"><div>{{ p.asignatura }}<span class="sub">{{ p.convocatoria }}</span></div></td>
                      <td data-etiqueta="Puntaje" class="num">{{ p.puntaje | number: '1.2-2' }}</td>
                      <td class="num"><a class="btn btn-secundario btn-pequeno" [routerLink]="['/coordinador/ayudantias/designar', p.idPostulacion]" [attr.aria-label]="'Designar a ' + p.estudiante">Designar</a></td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
            <app-paginacion [de]="d" (ir)="filtrar({ pagina: $event || null })" />
          } @else if (buscar()) { <div class="vacio"><p>Ningún ganador coincide con la búsqueda.</p><button type="button" class="btn btn-secundario" (click)="limpiar()">Limpiar filtros</button></div> }
          @else { <div class="vacio"><p>No hay ganadores por designar.</p></div> }
        } @else { <app-espera [consulta]="porDesignar" /> }
      } @else if (consulta.datos(); as d) {
        @if (d.contenido.length) {
          <div class="tabla-contenedor" [attr.aria-busy]="consulta.cargando()">
            <table class="tabla tabla-tarjetas">
              <caption class="sr-only">Ayudantías designadas</caption>
              <thead><tr><th scope="col">Ayudante</th><th scope="col">Asignatura</th><th scope="col">Docente responsable</th><th scope="col" class="num">Horas/semana</th><th scope="col">Estado</th></tr></thead>
              <tbody>
                @for (a of d.contenido; track a.id) {
                  <tr class="clicable" (click)="abrir(a.id)">
                    <td><a [routerLink]="[ruta, a.id]" (click)="$event.stopPropagation()">{{ a.estudiante }}</a></td>
                    <td data-etiqueta="Asignatura"><div>{{ a.asignatura }}<span class="sub">{{ coordina ? a.periodo : a.carrera + ', ' + a.periodo }}</span></div></td>
                    <td data-etiqueta="Docente">{{ a.docente }}</td>
                    <td data-etiqueta="Horas/semana" class="num">{{ a.horasSemanales | number: '1.0-1' }}</td>
                    <td data-etiqueta="Estado"><app-insignia [clave]="'ayudantia.' + a.estado" /></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <app-paginacion [de]="d" (ir)="filtrar({ pagina: $event || null })" />
        } @else if (buscar() || periodo() || estado()) { <div class="vacio"><p>Ninguna ayudantía coincide con los filtros.</p><button type="button" class="btn btn-secundario" (click)="limpiar()">Limpiar filtros</button></div> }
        @else { <div class="vacio"><p>Aún no hay ayudantías designadas.</p>@if (faltan()) { <button type="button" class="btn btn-primario" (click)="filtrar({ vista: 'por-designar' })">Ver ganadores por designar</button> }</div> }
      } @else { <app-espera [consulta]="consulta" /> }
    </div>
  `,
})
export class PaginaAyudantias {
  readonly vista = input('', { transform: textoDeRuta });
  readonly periodo = input('', { transform: textoDeRuta });
  readonly estado = input('', { transform: textoDeRuta });
  readonly buscar = input('', { transform: textoDeRuta });
  readonly pagina = input('', { transform: textoDeRuta });

  private readonly api = inject(ApiAyudantias);
  private readonly catalogos = inject(Catalogos);
  private readonly router = inject(Router);
  protected readonly coordina = this.router.url.startsWith('/coordinador');
  protected readonly ruta = this.coordina ? '/coordinador/ayudantias' : '/decano/ayudantias';
  protected readonly estados = ESTADOS;
  protected readonly texto = signal('');
  protected readonly faltan = signal(0);
  protected readonly pendientes = () => this.coordina && this.vista() === 'por-designar';
  protected readonly periodos = new Consulta(() => this.catalogos.periodos());
  protected readonly consulta = new Consulta(() => this.api.listar({ idPeriodo: this.periodo(), estado: this.estado(), buscar: this.buscar(), pagina: this.pagina() }));
  protected readonly porDesignar = new Consulta(() => this.api.porDesignar({ buscar: this.buscar(), pagina: this.pagina() }));
  private espera?: ReturnType<typeof setTimeout>;

  constructor() {
    this.periodos.cargar();
    // Si falla, la pestaña se muestra sin el número
    if (this.coordina) this.api.porDesignar({ tamano: 1 }).subscribe({ next: (p) => this.faltan.set(p.total), error: () => undefined });
    effect(() => {
      const consulta = this.pendientes() ? this.porDesignar : this.consulta;
      this.periodo(); this.estado(); this.pagina();
      this.texto.set(this.buscar());
      untracked(() => consulta.cargar());
    });
  }

  protected etiqueta(e: EstadoAyudantia): string { return defEstado('ayudantia.' + e).etiqueta; }

  /** Busca cuando se deja de escribir, no con cada letra. */
  protected escribir(texto: string): void {
    this.texto.set(texto);
    clearTimeout(this.espera);
    this.espera = setTimeout(() => this.filtrar({ buscar: texto.trim() }), 300);
  }
  protected filtrar(cambio: Partial<Record<keyof typeof VACIO | 'vista', string | number | null>>): void {
    const queryParams = Object.fromEntries(Object.entries({ pagina: null, ...cambio }).map(([k, v]) => [k, v || null]));
    void this.router.navigate([], { queryParams, queryParamsHandling: 'merge', replaceUrl: true });
  }
  protected limpiar(): void { this.filtrar(VACIO); }
  protected abrir(id: number): void { void this.router.navigate([this.ruta, id]); }
}
