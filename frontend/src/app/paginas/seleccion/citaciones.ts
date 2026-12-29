import { DatePipe } from '@angular/common';
import { Component, computed, effect, inject, input, linkedSignal, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Consulta, Envio } from '../../api/consulta';
import { ApiSeleccion } from '../../api/seleccion';
import type { PostulacionPorCalificar } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Mensajes } from '../../ui/mensajes';
import { Paginacion } from '../../ui/paginacion';
import { textoDeRuta } from '../../ui/parametro';

interface Fila { tema: string; fecha: string; lugar: string; }
const POR_PAGINA = 100;
const MINUTO = 60_000;
// La hora se escribe y se muestra siempre en la de Ecuador, sin importar el equipo
const enEcuador = (ms: number) => new Date(ms - 5 * 60 * MINUTO).toISOString().slice(0, 16);
const conZona = (local: string) => `${local}:00-05:00`;

/** Tema sorteado, fecha y lugar de la oposición, en orden de inscripción (CU-25; RF-022). */
@Component({
  selector: 'app-citaciones',
  imports: [FormsModule, RouterLink, DatePipe, Campo, Espera, ErrorEnvio, Paginacion],
  template: `
    @if (consulta.datos(); as o) {
      <nav class="migas" aria-label="Ubicación"><a routerLink="/seleccion">Selección</a> / <a [routerLink]="['/seleccion/asignaturas', o.id]">{{ o.asignatura }}</a> / <span aria-current="page">Citación</span></nav>
      <div class="encabezado-vista"><div><h1>Citación a la oposición</h1>
        <p class="subtitulo">{{ o.asignatura }} · {{ o.minutosPorPostulante }} minutos por postulante · Desde el {{ primerDia() | date: 'dd/MM/yyyy' : '-0500' }}</p></div></div>
      @if (!o.inscripcionCerrada) { <div class="vacio"><p>La inscripción termina el {{ o.inscripcionHasta | date: 'dd/MM/yyyy' }}. Después podrás citar a los postulantes.</p></div> }
      @else if (postulaciones.datos(); as d) {
        <div class="pila">
          @if (filas().length > 1) {
            <form class="seccion horario" aria-labelledby="t-hor" (ngSubmit)="proponer()">
              <h2 id="t-hor">Proponer horario</h2>
              <div class="fila-horario">
                <app-campo para="desde" etiqueta="Primera oposición" [error]="errorDesde()"><input id="desde" name="desde" type="datetime-local" step="300" [(ngModel)]="desde" /></app-campo>
                <app-campo para="lugar" etiqueta="Lugar (opcional)" [opcional]="true"><input id="lugar" name="lugar" maxlength="150" [(ngModel)]="lugar" /></app-campo>
                <button type="submit" class="btn btn-secundario">Completar la lista</button>
              </div>
            </form>
          }
          <form class="hoja" aria-labelledby="t-cit" (ngSubmit)="guardar()">
            <div class="hoja-cab"><h2 id="t-cit">Postulantes en orden de inscripción</h2></div>
            <ul class="lista">
              @for (p of filas(); track p.id) {
                @let f = datos()[p.id];
                <li>
                  <p class="quien"><span class="texto-sec">{{ p.orden }}</span> <strong>{{ p.estudiante }}</strong></p>
                  <app-campo [para]="'t' + p.id" etiqueta="Tema sorteado" [error]="error(p.id, 'tema')"><input [id]="'t' + p.id" [name]="'t' + p.id" maxlength="300" [(ngModel)]="f.tema" /></app-campo>
                  <app-campo [para]="'f' + p.id" etiqueta="Fecha y hora" [error]="error(p.id, 'fechaHora')"><input [id]="'f' + p.id" [name]="'f' + p.id" type="datetime-local" step="300" [(ngModel)]="f.fecha" /></app-campo>
                  <app-campo [para]="'l' + p.id" etiqueta="Lugar" [error]="error(p.id, 'lugar')"><input [id]="'l' + p.id" [name]="'l' + p.id" maxlength="150" [(ngModel)]="f.lugar" /></app-campo>
                </li>
              } @empty { <li class="texto-sec">No hay postulantes por citar.</li> }
            </ul>
            @if (filas().length) {
              <div class="pie pila-8"><app-error-envio [error]="envio.error()" />
                <div class="fila"><button type="submit" class="btn btn-primario" [disabled]="envio.enviando()">Guardar y avisar</button><span class="texto-sec pequeno">Solo recibirán aviso las citaciones nuevas o cambiadas.</span></div></div>
            }
            <app-paginacion [de]="d" (ir)="pagina.set($event)" />
          </form>
        </div>
      } @else { <app-espera [consulta]="postulaciones" /> }
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Asignatura no disponible</h1></div></div>
      <div class="vacio"><p>No integras la comisión de esta asignatura.</p><a class="btn btn-secundario" routerLink="/seleccion">Ver mis comisiones</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .horario { display: flex; flex-direction: column; gap: var(--e4); }
    .fila-horario { display: grid; grid-template-columns: 220px minmax(0, 1fr) auto; gap: var(--e4); align-items: start; }
    .fila-horario .btn { margin-top: 27px; }
    .lista > li { display: grid; grid-template-columns: minmax(0, 1fr) 210px minmax(0, 220px); gap: var(--e3) var(--e4); align-items: start; }
    .quien { grid-column: 1 / -1; display: flex; gap: 8px; }
    .pie { padding: 14px var(--hoja); border-top: var(--borde); }
    @media (max-width: 900px) { .fila-horario, .lista > li { grid-template-columns: 1fr; } .fila-horario .btn { margin-top: 0; } }
  `,
})
export class PaginaCitaciones {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiSeleccion);
  private readonly mensajes = inject(Mensajes);
  private readonly router = inject(Router);
  protected readonly envio = new Envio();
  protected readonly pagina = signal(0);
  protected readonly errorDesde = signal('');
  protected desde = '';
  protected lugar = '';
  /** Postulaciones que se enviaron, para ubicar el error que devuelve el servidor. */
  private enviadas: number[] = [];
  protected readonly consulta = new Consulta(() => this.api.concurso(this.id()));
  protected readonly postulaciones = new Consulta(() => this.api.postulaciones(this.id(), this.pagina(), POR_PAGINA));
  protected readonly primerDia = computed(() => Date.now() + (this.consulta.datos()?.diasCitacion ?? 0) * 24 * 60 * MINUTO);
  /** Quien ya fue calificado en la oposición o no se presentó no vuelve a citarse. */
  protected readonly filas = computed(() => {
    const promedios = this.consulta.datos()?.componentes.filter((c) => c.modo === 'PROMEDIO').map((c) => c.id) ?? [];
    return (this.postulaciones.datos()?.contenido ?? []).filter((p) => p.estado === 'ADMITIDA' && !p.puntajes.some((x) => promedios.includes(x.idComponente) && x.puntaje !== null));
  });
  protected readonly datos = linkedSignal<Record<number, Fila>>(() => Object.fromEntries(this.filas().map((p) => [p.id, this.actual(p)])));

  constructor() {
    effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); });
    effect(() => { this.pagina(); if (this.id()) untracked(() => this.postulaciones.cargar()); });
  }

  /** Un turno después de otro, sin cambiar los temas. */
  protected proponer(): void {
    this.errorDesde.set(this.desde ? '' : 'Elige la fecha y la hora.');
    if (!this.desde) return;
    const inicio = Date.parse(conZona(this.desde));
    const minutos = this.consulta.datos()!.minutosPorPostulante;
    this.datos.update((d) => Object.fromEntries(this.filas().map((p, i) => [p.id, { ...d[p.id], fecha: enEcuador(inicio + i * minutos * MINUTO), lugar: this.lugar.trim() || d[p.id].lugar }])));
  }

  protected guardar(): void {
    const cambiadas = this.filas().filter((p) => {
      const [a, b] = [this.actual(p), this.datos()[p.id]];
      return a.tema !== b.tema.trim() || a.fecha !== b.fecha || a.lugar !== b.lugar.trim();
    });
    if (!cambiadas.length) { this.mensajes.error('No hay citaciones nuevas ni cambiadas.'); return; }
    this.enviadas = cambiadas.map((p) => p.id);
    const citas = cambiadas.map((p) => {
      const f = this.datos()[p.id];
      return { idPostulacion: p.id, tema: f.tema, lugar: f.lugar, fechaHora: f.fecha ? conZona(f.fecha) : null };
    });
    void this.envio.hacer(this.api.citar(this.id(), citas), () => {
      this.mensajes.exito(citas.length === 1 ? 'Citación guardada.' : `${citas.length} citaciones guardadas.`);
      void this.router.navigate(['/seleccion/asignaturas', this.id()]);
    });
  }

  protected error(id: number, campo: string): string { return this.envio.campos()[`citaciones[${this.enviadas.indexOf(id)}].${campo}`] ?? ''; }

  private actual(p: PostulacionPorCalificar): Fila {
    return p.citacion ? { tema: p.citacion.tema, fecha: enEcuador(Date.parse(p.citacion.fechaHora)), lugar: p.citacion.lugar } : { tema: '', fecha: '', lugar: '' };
  }
}
