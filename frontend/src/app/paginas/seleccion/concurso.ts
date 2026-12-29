import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { Consulta } from '../../api/consulta';
import { ApiSeleccion } from '../../api/seleccion';
import type { PostulacionPorCalificar } from '../../api/tipos';
import { Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Paginacion } from '../../ui/paginacion';
import { textoDeRuta } from '../../ui/parametro';
import { Resultado } from './resultado';

/** Concurso de una asignatura: sus postulantes en orden de inscripción y lo que lleva calificado cada uno (CU-24 a CU-27). */
@Component({
  selector: 'app-concurso',
  imports: [RouterLink, DatePipe, DecimalPipe, Insignia, Icono, Espera, Paginacion, Resultado],
  template: `
    @if (consulta.datos(); as o) {
      <nav class="migas" aria-label="Ubicación"><a routerLink="/seleccion">Selección</a> / <span aria-current="page">{{ o.asignatura }}</span></nav>
      <div class="encabezado-vista">
        <div>
          <div class="titulo-estado"><h1>{{ o.asignatura }}</h1><app-insignia [clave]="'concurso.' + o.estado" /></div>
          <p class="subtitulo">{{ o.convocatoria }} · {{ o.cupos }} {{ o.cupos === 1 ? 'cupo' : 'cupos' }} · Puntaje mínimo {{ o.puntajeMinimo | number: '1.0-2' }}</p>
        </div>
        @if (o.estado === 'ACTIVA' && o.inscripcionCerrada) { <a class="btn btn-secundario" [routerLink]="['/seleccion/asignaturas', o.id, 'citacion']">Citar a la oposición</a> }
      </div>
      @if (o.faltantes.length) { <div class="franja tono-aviso aviso"><app-icono nombre="triangle-alert" /><p>La comisión no está completa y todavía no puede calificar. El coordinador debe registrar a quienes faltan.</p></div> }
      <section class="hoja" aria-labelledby="t-pos">
        <div class="hoja-cab"><h2 id="t-pos">Postulantes</h2></div>
        @if (postulaciones.datos(); as d) {
          @if (d.contenido.length) {
            <div class="tabla-contenedor" [attr.aria-busy]="postulaciones.cargando()">
              <table class="tabla tabla-tarjetas">
                <caption class="sr-only">Postulantes en orden de inscripción</caption>
                <thead><tr><th scope="col" class="num">Orden</th><th scope="col">Estudiante</th><th scope="col">Oposición</th>
                  @for (c of o.componentes; track c.id) { <th scope="col" class="num">{{ c.nombre }}<span class="sub">sobre {{ c.puntajeMaximo | number: '1.0-2' }}</span></th> }<th scope="col">Estado</th></tr></thead>
                <tbody>
                  @for (p of d.contenido; track p.id) {
                    <tr class="clicable" (click)="abrir(p)">
                      <td data-etiqueta="Orden" class="num">{{ p.orden }}</td>
                      <th scope="row"><a [routerLink]="['/seleccion/postulaciones', p.id]" (click)="$event.stopPropagation()">{{ p.estudiante }}</a></th>
                      <td data-etiqueta="Oposición">@if (p.citacion; as x) { <div>{{ x.fechaHora | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}<span class="sub">{{ x.lugar }}</span></div> } @else { <span class="texto-sec">Sin fecha</span> }</td>
                      @for (x of p.puntajes; track x.idComponente; let i = $index) {
                        <td [attr.data-etiqueta]="o.componentes[i].nombre" class="num">@if (x.puntaje !== null) { <div>{{ x.puntaje | number: '1.2-2' }}@if (!x.completo) { <span class="sub">incompleto</span> }</div> } @else { <span class="texto-sec">—</span> }</td>
                      }
                      <td data-etiqueta="Estado"><app-insignia [clave]="'postulacion.' + p.estado" /></td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
            <app-paginacion [de]="d" (ir)="pagina.set($event)" />
          } @else { <div class="vacio"><p>Aún no hay postulantes admitidos.</p></div> }
        } @else { <app-espera [consulta]="postulaciones" /> }
      </section>
      <app-resultado class="resultado" [concurso]="o" (cerrada)="actualizar()" />
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Asignatura no disponible</h1></div></div>
      <div class="vacio"><p>No integras la comisión de esta asignatura.</p><a class="btn btn-secundario" routerLink="/seleccion">Ver mis comisiones</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `.aviso { margin-bottom: var(--e5); } .resultado { display: block; margin-top: var(--e5); }`,
})
export class PaginaConcurso {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiSeleccion);
  private readonly router = inject(Router);
  protected readonly pagina = signal(0);
  protected readonly consulta = new Consulta(() => this.api.concurso(this.id()));
  protected readonly postulaciones = new Consulta(() => this.api.postulaciones(this.id(), this.pagina()));

  constructor() {
    effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); });
    effect(() => { this.pagina(); if (this.id()) untracked(() => this.postulaciones.cargar()); });
  }

  protected actualizar(): void { this.consulta.cargar(); this.postulaciones.cargar(); }

  protected abrir(p: PostulacionPorCalificar): void { void this.router.navigate(['/seleccion/postulaciones', p.id]); }
}
