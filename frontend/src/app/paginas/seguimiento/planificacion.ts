import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta, Envio } from '../../api/consulta';
import { leerProblema } from '../../api/problema';
import type { NuevaSesion, SemanaPlanificada, SesionPlanificada } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Mensajes } from '../../ui/mensajes';

/** Planificación de una semana (CU-34; RF-028). El ayudante la edita completa; el docente la consulta. */
@Component({
  selector: 'app-planificacion',
  imports: [FormsModule, RouterLink, DatePipe, DecimalPipe, Campo, ErrorEnvio, Espera, Icono],
  template: `
    @if (consulta.datos(); as s) {
      <section class="hoja" aria-labelledby="t-sem" [attr.aria-busy]="consulta.cargando()">
        <div class="hoja-cab cabecera">
          <div class="fila semana">
            @if (!edicion()) { <button type="button" class="btn btn-secundario btn-pequeno" [disabled]="s.semana <= s.primera" (click)="ir(s.semana, -7)" aria-label="Semana anterior"><app-icono nombre="chevron-left" /></button> }
            <h2 id="t-sem">Semana del {{ s.desde | date: 'dd/MM' }} al {{ s.hasta | date: 'dd/MM/yyyy' }}</h2>
            @if (!edicion()) { <button type="button" class="btn btn-secundario btn-pequeno" [disabled]="s.semana >= s.ultima" (click)="ir(s.semana, 7)" aria-label="Semana siguiente"><app-icono nombre="chevron-right" /></button> }
          </div>
          <p class="texto-sec" [class.excede]="horas() > s.horasSemanales" aria-live="polite">{{ horas() | number: '1.0-2' }} de {{ s.horasSemanales | number: '1.0-1' }} horas</p>
        </div>
        @if (edicion(); as e) {
          <form class="hoja-cuerpo pila" (ngSubmit)="guardar(s)">
            <app-error-envio [error]="envio.error()" />
            @for (n of e; track n; let i = $index) {
              <fieldset class="sesion">
                <legend class="sr-only">Actividad {{ i + 1 }}</legend>
                <app-campo class="dia" [para]="'dia-' + i" etiqueta="Día" [error]="error(i, 'fecha')">
                  <select [id]="'dia-' + i" [name]="'dia-' + i" [(ngModel)]="n.fecha">@for (d of dias(); track d) { <option [value]="d">{{ d | date: 'EEEE dd/MM' }}</option> }</select></app-campo>
                <app-campo [para]="'ini-' + i" etiqueta="Desde" [error]="error(i, 'horaInicio')"><input [id]="'ini-' + i" [name]="'ini-' + i" type="time" [ngModel]="n.horaInicio" (ngModelChange)="n.horaInicio = $event; contar()" /></app-campo>
                <app-campo [para]="'fin-' + i" etiqueta="Hasta" [error]="error(i, 'horaFin')"><input [id]="'fin-' + i" [name]="'fin-' + i" type="time" [ngModel]="n.horaFin" (ngModelChange)="n.horaFin = $event; contar()" /></app-campo>
                <app-campo class="actividad" [para]="'act-' + i" etiqueta="Actividad" [error]="error(i, 'actividadPrevista')"><input [id]="'act-' + i" [name]="'act-' + i" maxlength="300" [(ngModel)]="n.actividadPrevista" /></app-campo>
                <app-campo class="lugar" [para]="'lug-' + i" etiqueta="Lugar (opcional)" [opcional]="true" [error]="error(i, 'lugar')"><input [id]="'lug-' + i" [name]="'lug-' + i" maxlength="150" [(ngModel)]="n.lugar" /></app-campo>
                <button type="button" class="btn btn-texto peligro quitar" (click)="quitar(i)" [attr.aria-label]="'Quitar la actividad ' + (i + 1)"><app-icono nombre="trash-2" /></button>
              </fieldset>
            } @empty { <p class="texto-sec">Sin actividades. Si guardas, la semana queda vacía.</p> }
            <div class="fila">
              <button type="button" class="btn btn-secundario" (click)="agregar(s)"><app-icono nombre="plus" />Agregar actividad</button>
              @if (!e.length && s.semana > s.primera) { <button type="button" class="btn btn-secundario" [disabled]="copiando()" (click)="copiar(s)">Copiar la semana anterior</button> }
            </div>
            <div class="fila"><button type="submit" class="btn btn-primario" [disabled]="envio.enviando()">Guardar semana</button><button type="button" class="btn btn-secundario" (click)="edicion.set(null)">Cancelar</button></div>
          </form>
        }
        @let fijas = edicion() ? registradas(s) : s.sesiones;
        @if (fijas.length) {
          <ul class="lista" [attr.aria-label]="edicion() ? 'Actividades ya registradas' : 'Actividades planificadas'">
            @for (x of fijas; track x.id) {
              <li>
                <p class="cuando"><span class="fuerte">{{ x.fecha | date: 'EEEE dd/MM' }}</span><br />{{ x.horaInicio }} a {{ x.horaFin }}</p>
                <div class="crece"><p>{{ x.actividadPrevista }}</p>@if (x.lugar) { <p class="texto-sec pequeno">{{ x.lugar }}</p> }</div>
                @if (x.registrada) { <span class="texto-sec pequeno">Registrada</span> }
                @else if (editable(s) && x.fecha <= hoy) { <a class="btn btn-secundario btn-pequeno" [routerLink]="['/estudiante/ayudantias', ayudantia(), 'actividades', 'nueva']" [queryParams]="{ sesion: x.id, dia: x.fecha }" [attr.aria-label]="'Registrar ' + x.actividadPrevista">Registrar</a> }
              </li>
            }
          </ul>
        } @else if (!edicion()) { <div class="vacio"><p>No hay actividades planificadas esta semana.</p></div> }
        @if (editable(s) && !edicion()) { <div class="pie"><button type="button" class="btn" [class.btn-primario]="!s.sesiones.length" [class.btn-secundario]="s.sesiones.length" (click)="editar(s)">{{ s.sesiones.length ? 'Cambiar planificación' : 'Planificar semana' }}</button></div> }
      </section>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .cabecera { flex-wrap: wrap; }
    .semana { flex-wrap: nowrap; }
    .excede { color: var(--error-700); font-weight: 600; }
    .sesion { border: none; margin: 0; padding: 0 0 var(--e4); border-bottom: var(--borde); display: grid; grid-template-columns: minmax(150px, 1fr) 120px 120px minmax(0, 2fr) minmax(0, 1fr) auto; gap: 10px 12px; align-items: start; }
    .quitar { margin-top: 26px; }
    .cuando { width: 150px; }
    .cuando .fuerte { display: inline-block; }
    .cuando .fuerte::first-letter { text-transform: uppercase; }
    .pie { padding: 14px var(--hoja); border-top: var(--borde); }
    @media (max-width: 1000px) {
      .sesion { grid-template-columns: 1fr 1fr; }
      .dia, .actividad, .lugar { grid-column: 1 / -1; }
      .quitar { margin-top: 0; justify-self: start; }
    }
    @media (max-width: 600px) { .lista > li { flex-wrap: wrap; } .cuando { width: 100%; } }
  `,
})
export class PlanificacionSemanal {
  readonly ayudantia = input.required<number>();
  private readonly api = inject(ApiAyudantias);
  private readonly mensajes = inject(Mensajes);
  private readonly edita = inject(Router).url.startsWith('/estudiante/');
  protected readonly hoy = new Intl.DateTimeFormat('sv', { timeZone: 'America/Guayaquil' }).format();
  private readonly dia = signal('');
  protected readonly consulta = new Consulta(() => this.api.planificacion(this.ayudantia(), this.dia()));
  protected readonly envio = new Envio();
  /** Las que aún se pueden cambiar; nulo si solo se consulta. */
  protected readonly edicion = signal<NuevaSesion[] | null>(null);
  protected readonly copiando = signal(false);
  protected readonly dias = computed(() => {
    const s = this.consulta.datos();
    const dias: string[] = [];
    for (let d = s?.desde ?? ''; s && d <= s.hasta; d = sumar(d, 1)) dias.push(d);
    return dias;
  });
  protected readonly horas = computed(() => {
    const s = this.consulta.datos();
    if (!s) return 0;
    const e = this.edicion();
    return [...(e ? [...this.registradas(s), ...e] : s.sesiones)].reduce((t, x) => t + Math.max(0, minutos(x.horaFin) - minutos(x.horaInicio) || 0), 0) / 60;
  });

  constructor() { effect(() => { this.ayudantia(); this.dia(); untracked(() => this.consulta.cargar()); }); }

  protected editable(s: SemanaPlanificada): boolean { return this.edita && s.editable; }
  protected registradas(s: SemanaPlanificada): SesionPlanificada[] { return s.sesiones.filter((x) => x.registrada); }
  protected error(i: number, campo: string): string | undefined { return this.envio.campos()[`sesiones[${i}].${campo}`]; }
  protected ir(semana: string, dias: number): void { this.dia.set(sumar(semana, dias)); }

  protected editar(s: SemanaPlanificada): void {
    this.envio.limpiar();
    this.edicion.set(s.sesiones.filter((x) => !x.registrada).map(({ fecha, horaInicio, horaFin, actividadPrevista, lugar }) => ({ fecha, horaInicio, horaFin, actividadPrevista, lugar })));
    if (!s.sesiones.length) this.agregar(s);
  }
  protected agregar(s: SemanaPlanificada): void {
    this.edicion.update((e) => [...e!, { fecha: e!.at(-1)?.fecha ?? s.desde, horaInicio: null, horaFin: null, actividadPrevista: '', lugar: null }]);
  }
  protected quitar(i: number): void {
    this.envio.limpiar();
    this.edicion.update((e) => e!.filter((_, j) => j !== i));
  }
  /** Las horas cambian dentro de cada fila. */
  protected contar(): void { this.edicion.update((e) => [...e!]); }

  protected copiar(s: SemanaPlanificada): void {
    this.copiando.set(true);
    this.api.planificacion(this.ayudantia(), sumar(s.semana, -7)).subscribe({
      next: (anterior) => {
        this.copiando.set(false);
        const copia = anterior.sesiones.map(({ fecha, horaInicio, horaFin, actividadPrevista, lugar }) => ({ fecha: sumar(fecha, 7), horaInicio, horaFin, actividadPrevista, lugar })).filter((x) => x.fecha >= s.desde && x.fecha <= s.hasta);
        if (copia.length) this.edicion.set(copia); else this.mensajes.error('La semana anterior no tiene actividades planificadas.');
      },
      error: (e) => { this.copiando.set(false); this.mensajes.error(leerProblema(e).mensaje); },
    });
  }

  protected guardar(s: SemanaPlanificada): void {
    const sesiones = this.edicion()!.map((x) => ({ ...x, horaInicio: x.horaInicio || null, horaFin: x.horaFin || null }));
    void this.envio.hacer(this.api.planificar(this.ayudantia(), s.semana, sesiones), (guardada) => {
      this.edicion.set(null);
      this.consulta.datos.set(guardada);
      this.mensajes.exito('Planificación guardada.');
    });
  }
}

const sumar = (dia: string, dias: number): string => new Date(Date.parse(dia) + dias * 86_400_000).toISOString().slice(0, 10);
const minutos = (hora: string | null): number => { const [h, m] = (hora || 'x').split(':'); return +h * 60 + +m; };
