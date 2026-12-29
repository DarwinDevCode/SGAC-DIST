import { DatePipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Consulta } from '../../api/consulta';
import { ApiRevision } from '../../api/revision';
import type { EstadoPostulacion, PostulacionPorRevisar, TareaDeRevision } from '../../api/tipos';
import { Sesion } from '../../sesion/sesion';
import { Espera } from '../../ui/espera';
import { defEstado } from '../../ui/estados';
import { Insignia } from '../../ui/insignia';
import { Paginacion } from '../../ui/paginacion';
import { textoDeRuta } from '../../ui/parametro';

const ESTADOS: EstadoPostulacion[] = ['ENVIADA', 'ADMITIDA', 'NO_ADMITIDA', 'DESISTIDA', 'ANULADA'];
const TAREAS: { id: TareaDeRevision; texto: string }[] = [{ id: 'DOCUMENTOS', texto: 'Documentos por revisar' }, { id: 'AVAL', texto: 'Sin aval' }, { id: 'ADMISION', texto: 'Por decidir' }];
/** Lo que le corresponde a cada rol. */
const DEL_ROL: Record<string, TareaDeRevision[]> = { COORDINADOR: ['DOCUMENTOS', 'AVAL', 'ADMISION'], DOCENTE: ['AVAL'] };
const VACIO = { convocatoria: null, asignatura: null, estado: null, tarea: null, buscar: null, pagina: null };

/**
 * Postulaciones a cargo del coordinador o del docente (CU-20). Los filtros van en la dirección: al volver de una postulación,
 * la lista queda como estaba.
 */
@Component({
  selector: 'app-por-revisar',
  imports: [FormsModule, RouterLink, DatePipe, Insignia, Espera, Paginacion],
  template: `
    <div class="encabezado-vista"><div><h1>Postulaciones</h1></div></div>
    @if (convocatorias.datos(); as cs) {
      @if (cs.length) {
        <div class="hoja">
          <div class="segmentos" role="group" aria-label="Pendientes">
            <button type="button" [attr.aria-pressed]="!tarea()" (click)="filtrar({ tarea: null })">Todas</button>
            @for (t of tareas; track t.id) { <button type="button" [attr.aria-pressed]="tarea() === t.id" (click)="filtrar({ tarea: t.id, estado: null })">{{ t.texto }}</button> }
          </div>
          <div class="filtros" role="group" aria-label="Filtros">
            <div class="campo busqueda"><label for="f-b">Estudiante</label><input id="f-b" type="search" [ngModel]="texto()" (ngModelChange)="escribir($event)" /></div>
            <div class="campo"><label for="f-c">Convocatoria</label>
              <select id="f-c" [ngModel]="convocatoria()" (ngModelChange)="filtrar({ convocatoria: $event, asignatura: null })"><option value="">Todas</option>@for (c of cs; track c.id) { <option [value]="c.id">{{ c.nombre }}</option> }</select></div>
            <div class="campo"><label for="f-a">Asignatura</label>
              <select id="f-a" [ngModel]="asignatura()" (ngModelChange)="filtrar({ asignatura: $event })"><option value="">Todas</option>
                @for (g of asignaturas(); track g.id) {
                  @if (convocatoria()) { @for (a of g.asignaturas; track a.idOferta) { <option [value]="a.idOferta">{{ a.nombre }}</option> } }
                  @else { <optgroup [label]="g.nombre">@for (a of g.asignaturas; track a.idOferta) { <option [value]="a.idOferta">{{ a.nombre }}</option> }</optgroup> }
                }</select></div>
            @if (!tarea()) {
              <div class="campo"><label for="f-e">Estado</label>
                <select id="f-e" [ngModel]="estado()" (ngModelChange)="filtrar({ estado: $event })"><option value="">Todos</option>@for (e of estados; track e) { <option [value]="e">{{ etiqueta(e) }}</option> }</select></div>
            }
          </div>
          @if (consulta.datos(); as d) {
            @if (d.contenido.length) {
              <div class="tabla-contenedor" [attr.aria-busy]="consulta.cargando()">
                <table class="tabla tabla-tarjetas">
                  <caption class="sr-only">Postulaciones</caption>
                  <thead><tr><th scope="col">Estudiante</th><th scope="col">Asignatura</th><th scope="col">Enviada</th><th scope="col">Documentos</th><th scope="col">Aval</th><th scope="col">Estado</th></tr></thead>
                  <tbody>
                    @for (p of d.contenido; track p.id) {
                      <tr class="clicable" (click)="abrir(p)">
                        <td><a [routerLink]="[ruta(), p.id]" (click)="$event.stopPropagation()">{{ p.estudiante }}</a></td>
                        <td data-etiqueta="Asignatura"><div>{{ p.asignatura }}<span class="sub">{{ p.convocatoria }}</span></div></td>
                        <td data-etiqueta="Enviada">{{ p.enviadaEn | date: 'dd/MM/yyyy' : '-0500' }}</td>
                        <td data-etiqueta="Documentos">{{ documentos(p) }}</td>
                        <td data-etiqueta="Aval">{{ p.avalFavorable === null ? 'Sin aval' : p.avalFavorable ? 'Favorable' : 'No favorable' }}</td>
                        <td data-etiqueta="Estado"><app-insignia [clave]="'postulacion.' + p.estado" /></td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
              <app-paginacion [de]="d" (ir)="filtrar({ pagina: $event || null })" />
            } @else {
              <div class="vacio"><p>Ninguna postulación coincide con los filtros.</p><button type="button" class="btn btn-secundario" (click)="limpiar()">Limpiar filtros</button></div>
            }
          } @else { <app-espera [consulta]="consulta" /> }
        </div>
      } @else { <div class="vacio"><p>Aún no hay postulaciones.</p></div> }
    } @else { <app-espera [consulta]="convocatorias" /> }
  `,
})
export class PorRevisar {
  readonly convocatoria = input('', { transform: textoDeRuta });
  readonly asignatura = input('', { transform: textoDeRuta });
  readonly estado = input('', { transform: textoDeRuta });
  readonly tarea = input('', { transform: textoDeRuta });
  readonly buscar = input('', { transform: textoDeRuta });
  readonly pagina = input('', { transform: textoDeRuta });

  private readonly api = inject(ApiRevision);
  private readonly router = inject(Router);
  protected readonly estados = ESTADOS;
  private readonly rol = inject(Sesion).rol()?.rol ?? '';
  protected readonly tareas = TAREAS.filter((t) => DEL_ROL[this.rol]?.includes(t.id));
  protected readonly texto = signal('');
  protected readonly ruta = signal(this.router.url.split('?')[0]).asReadonly();
  protected readonly convocatorias = new Consulta(() => this.api.convocatorias());
  protected readonly asignaturas = computed(() => (this.convocatorias.datos() ?? []).filter((c) => !this.convocatoria() || c.id === Number(this.convocatoria())));
  protected readonly consulta = new Consulta(() => this.api.listar({
    idConvocatoria: this.convocatoria(), idOferta: this.asignatura(), estado: this.estado(), tarea: this.tarea(), buscar: this.buscar(), pagina: this.pagina(),
  }));
  private espera?: ReturnType<typeof setTimeout>;

  constructor() {
    this.convocatorias.cargar();
    effect(() => {
      this.convocatoria(); this.asignatura(); this.estado(); this.tarea(); this.pagina();
      this.texto.set(this.buscar());
      untracked(() => this.consulta.cargar());
    });
  }

  protected etiqueta(e: EstadoPostulacion): string { return defEstado('postulacion.' + e).etiqueta; }
  protected documentos(p: PostulacionPorRevisar): string {
    const partes = [
      p.documentosPorRevisar ? `${p.documentosPorRevisar} por revisar` : '',
      p.documentosObservados ? `${p.documentosObservados} ${p.documentosObservados === 1 ? 'observado' : 'observados'}` : '',
    ].filter(Boolean);
    return partes.join(', ') || 'Aprobados';
  }

  /** Busca cuando se deja de escribir, no con cada letra. */
  protected escribir(texto: string): void {
    this.texto.set(texto);
    clearTimeout(this.espera);
    this.espera = setTimeout(() => this.filtrar({ buscar: texto.trim() }), 300);
  }
  protected filtrar(cambio: Partial<Record<keyof typeof VACIO, string | number | null>>): void {
    const queryParams = Object.fromEntries(Object.entries({ pagina: null, ...cambio }).map(([k, v]) => [k, v || null]));
    void this.router.navigate([], { queryParams, queryParamsHandling: 'merge', replaceUrl: true });
  }
  protected limpiar(): void { this.filtrar(VACIO); }
  protected abrir(p: PostulacionPorRevisar): void { void this.router.navigate([this.ruta(), p.id]); }
}
