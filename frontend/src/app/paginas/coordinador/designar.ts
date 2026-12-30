import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta, Envio } from '../../api/consulta';
import type { Designacion } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';

/** Designación del ganador de un cupo (CU-31; RF-027) o de quien reemplaza a un ayudante (CU-32; RF-036). Propone lo que ya se fijó en la convocatoria. */
@Component({
  selector: 'app-designar',
  imports: [FormsModule, RouterLink, DatePipe, DecimalPipe, Campo, ErrorEnvio, Espera, Icono],
  template: `
    @if (consulta.datos(); as p) {
      <nav class="migas" aria-label="Ubicación"><a [routerLink]="volver()" [queryParams]="porDesignar()">{{ p.reemplazaA ? 'Reemplazo de ' + p.reemplazaA : 'Ayudantías' }}</a> / <span aria-current="page">Designar</span></nav>
      <div class="encabezado-vista"><div><h1>{{ p.reemplazaA ? 'Designar reemplazo' : 'Designar ayudante' }}</h1><p class="subtitulo">{{ p.asignatura }} · {{ p.convocatoria }}</p></div></div>
      @if (p.impedimento) { <div class="franja tono-aviso"><app-icono nombre="triangle-alert" /><p>No se puede designar a {{ p.estudiante }}. {{ p.impedimento }}</p></div> }
      <form class="seccion pila formulario" (ngSubmit)="designar()">
        <app-error-envio [error]="envio.error()" />
        <dl class="datos">
          <dt>{{ p.reemplazaA ? 'Estudiante' : 'Ganador' }}</dt><dd>{{ p.estudiante }}, {{ p.puntaje | number: '1.2-2' }} puntos</dd>
          <dt>Período</dt><dd>{{ p.periodo }}, @if (!p.reemplazaA) { del {{ p.periodoDesde | date: 'dd/MM/yyyy' }} al } @else { hasta el } {{ p.periodoHasta | date: 'dd/MM/yyyy' }}</dd>
          @if (p.reemplazaA) { <dt>Reemplaza a</dt><dd>{{ p.reemplazaA }}, desde el {{ p.periodoDesde | date: 'dd/MM/yyyy' }}</dd> }
        </dl>
        <app-campo para="d-doc" etiqueta="Docente responsable" [error]="envio.campos()['idDocente']">
          <select id="d-doc" name="docente" [(ngModel)]="d.idDocente"><option [ngValue]="null">Elige a un docente</option>@for (x of p.docentes; track x.id) { <option [ngValue]="x.id">{{ x.nombre }}</option> }</select>
        </app-campo>
        <div class="rejilla-3">
          <app-campo para="d-mod" etiqueta="Modalidad" [error]="envio.campos()['idModalidad']">
            <select id="d-mod" name="modalidad" [ngModel]="modalidad()" (ngModelChange)="modalidad.set($event)">@for (m of p.modalidades; track m.id) { <option [ngValue]="m.id">{{ m.nombre }}</option> }</select>
          </app-campo>
          <app-campo para="d-hor" etiqueta="Horas semanales" [ayuda]="rango()" [error]="envio.campos()['horasSemanales']"><input id="d-hor" name="horas" type="number" min="0" step="0.5" [(ngModel)]="d.horasSemanales" /></app-campo>
          <app-campo para="d-ini" etiqueta="Fecha de inicio" [error]="envio.campos()['fechaInicio']"><input id="d-ini" name="inicio" type="date" [min]="p.periodoDesde" [max]="p.periodoHasta" [(ngModel)]="d.fechaInicio" /></app-campo>
        </div>
        <div class="fila"><button type="submit" class="btn btn-primario" [disabled]="!!p.impedimento || envio.enviando()">Designar</button><a class="btn btn-secundario" [routerLink]="volver()" [queryParams]="porDesignar()">Cancelar</a></div>
      </form>
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Designar ayudante</h1></div></div>
      <div class="vacio"><p>{{ consulta.error() }}</p><a class="btn btn-secundario" routerLink="/coordinador/ayudantias">Ver ayudantías</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `.franja { margin-bottom: var(--e4); }`,
})
export class Designar {
  /** La postulación que se designa. */
  readonly id = input('', { transform: textoDeRuta });
  /** La ayudantía cuyo cupo ocupa, si es un reemplazo. */
  readonly idReemplazada = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiAyudantias);
  private readonly router = inject(Router);
  private readonly mensajes = inject(Mensajes);
  protected readonly volver = computed(() => (this.idReemplazada() ? `/coordinador/ayudantias/${this.idReemplazada()}/reemplazo` : '/coordinador/ayudantias'));
  protected readonly porDesignar = computed(() => (this.idReemplazada() ? null : { vista: 'por-designar' }));
  protected readonly consulta = new Consulta(() => (this.idReemplazada() ? this.api.propuestaDeReemplazo(this.idReemplazada(), this.id()) : this.api.propuesta(this.id())));
  protected readonly envio = new Envio();
  protected readonly modalidad = signal<number | null>(null);
  protected d: Omit<Designacion, 'idPostulacion' | 'idModalidad' | 'idReemplazaA'> = { idDocente: null, horasSemanales: null, fechaInicio: null };
  protected readonly rango = computed(() => {
    const m = this.consulta.datos()?.modalidades.find((x) => x.id === this.modalidad());
    return m ? `Entre ${escrito(m.horasMin)} y ${escrito(m.horasMax)}.` : '';
  });

  constructor() {
    effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); });
    effect(() => {
      const p = this.consulta.datos();
      if (!p) return;
      this.modalidad.set(p.modalidades.some((m) => m.id === p.idModalidad) ? p.idModalidad : null);
      this.d = { idDocente: p.idDocente, horasSemanales: p.horasSemanales, fechaInicio: p.fechaInicio };
    });
  }

  protected designar(): void {
    const { idPostulacion } = this.consulta.datos()!;
    void this.envio.hacer(this.api.designar({ ...this.d, idPostulacion, idModalidad: this.modalidad(), fechaInicio: this.d.fechaInicio || null, idReemplazaA: this.idReemplazada() ? Number(this.idReemplazada()) : null }), (a) => {
      this.mensajes.exito(`${a.estudiante} es ayudante de ${a.asignatura}.`);
      void this.router.navigate(['/coordinador/ayudantias', a.id], { replaceUrl: true });
    });
  }
}

const escrito = (n: number): string => String(n).replace('.', ',');
