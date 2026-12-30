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

/** Designación del ganador de un cupo (CU-31; RF-027). Propone lo que ya se fijó en la convocatoria. */
@Component({
  selector: 'app-designar',
  imports: [FormsModule, RouterLink, DatePipe, DecimalPipe, Campo, ErrorEnvio, Espera, Icono],
  template: `
    @if (consulta.datos(); as p) {
      <nav class="migas" aria-label="Ubicación"><a routerLink="/coordinador/ayudantias" [queryParams]="porDesignar">Ayudantías</a> / <span aria-current="page">Designar</span></nav>
      <div class="encabezado-vista"><div><h1>Designar ayudante</h1><p class="subtitulo">{{ p.asignatura }} · {{ p.convocatoria }}</p></div></div>
      @if (p.impedimento) { <div class="franja tono-aviso"><app-icono nombre="triangle-alert" /><p>No se puede designar a {{ p.estudiante }}. {{ p.impedimento }}</p></div> }
      <form class="seccion pila formulario" (ngSubmit)="designar()">
        <app-error-envio [error]="envio.error()" />
        <dl class="datos">
          <dt>Ganador</dt><dd>{{ p.estudiante }}, {{ p.puntaje | number: '1.2-2' }} puntos</dd>
          <dt>Período</dt><dd>{{ p.periodo }}, del {{ p.periodoDesde | date: 'dd/MM/yyyy' }} al {{ p.periodoHasta | date: 'dd/MM/yyyy' }}</dd>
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
        <div class="fila"><button type="submit" class="btn btn-primario" [disabled]="!!p.impedimento || envio.enviando()">Designar</button><a class="btn btn-secundario" routerLink="/coordinador/ayudantias" [queryParams]="porDesignar">Cancelar</a></div>
      </form>
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Designar ayudante</h1></div></div>
      <div class="vacio"><p>Este ganador ya fue designado o no es de tu carrera.</p><a class="btn btn-secundario" routerLink="/coordinador/ayudantias">Ver ayudantías</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `.franja { margin-bottom: var(--e4); }`,
})
export class Designar {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiAyudantias);
  private readonly router = inject(Router);
  private readonly mensajes = inject(Mensajes);
  protected readonly porDesignar = { vista: 'por-designar' };
  protected readonly consulta = new Consulta(() => this.api.propuesta(this.id()));
  protected readonly envio = new Envio();
  protected readonly modalidad = signal<number | null>(null);
  protected d: Omit<Designacion, 'idPostulacion' | 'idModalidad'> = { idDocente: null, horasSemanales: null, fechaInicio: null };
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
    void this.envio.hacer(this.api.designar({ ...this.d, idPostulacion, idModalidad: this.modalidad(), fechaInicio: this.d.fechaInicio || null }), (a) => {
      this.mensajes.exito(`${a.estudiante} es ayudante de ${a.asignatura}.`);
      void this.router.navigate(['/coordinador/ayudantias', a.id], { replaceUrl: true });
    });
  }
}

const escrito = (n: number): string => String(n).replace('.', ',');
