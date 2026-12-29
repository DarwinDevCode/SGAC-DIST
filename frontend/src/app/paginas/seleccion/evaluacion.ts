import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, effect, inject, input, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Consulta, Envio } from '../../api/consulta';
import { leerProblema } from '../../api/problema';
import { ApiSeleccion } from '../../api/seleccion';
import type { DocumentoDelPostulante, EvaluacionDePostulacion } from '../../api/tipos';
import { descargar } from '../../ui/archivos';
import { Confirmacion } from '../../ui/confirmacion';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';
import { Calificar } from './calificar';

/** Calificación de un postulante por la comisión: méritos, oposición o inasistencia (CU-24, CU-26, CU-30). */
@Component({
  selector: 'app-evaluacion',
  imports: [RouterLink, DatePipe, DecimalPipe, Insignia, Icono, Espera, ErrorEnvio, Calificar],
  template: `
    @if (consulta.datos(); as e) {
      <nav class="migas" aria-label="Ubicación"><a routerLink="/seleccion">Selección</a> / <a [routerLink]="['/seleccion/asignaturas', e.idOferta]">{{ e.asignatura }}</a> / <span aria-current="page">{{ e.estudiante }}</span></nav>
      <div class="encabezado-vista"><div>
        <div class="titulo-estado"><h1>{{ e.estudiante }}</h1><app-insignia [clave]="'postulacion.' + e.estado" /></div>
        <p class="subtitulo">{{ e.asignatura }} · {{ e.convocatoria }}</p>
      </div></div>
      <div class="rejilla-principal">
        <div class="pila contenido-max">
          <app-error-envio [error]="envio.error()" />
          @for (c of e.componentes; track c.componente.id) {
            <app-calificar [postulacion]="e" [evaluacion]="c" (guardada)="consulta.datos.set($event)">
              @if (c.componente.modo === 'PROMEDIO' && !e.impideInasistencia) { <button type="button" class="btn btn-secundario" [disabled]="envio.enviando()" (click)="noSePresento(e)">No se presentó</button> }
            </app-calificar>
          }
          @if (e.correcciones.length) {
            <section class="hoja" aria-labelledby="t-cor"><div class="hoja-cab"><h2 id="t-cor">Correcciones</h2></div>
              <ul class="lista">
                @for (x of e.correcciones; track $index) {
                  <li><div class="crece"><p class="fuerte">{{ x.detalle }}</p><p>Antes: {{ x.valorAnterior }}</p><p>Ahora: {{ x.valorNuevo }}</p>
                    <p class="texto-sec pequeno">{{ x.motivo }}</p>
                    <p class="texto-sec pequeno">{{ x.autor }}, {{ x.corregidaEn | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}@if (x.resolucion) { · {{ x.resolucion }} }</p></div></li>
                }
              </ul></section>
          }
        </div>
        <div class="pila contenido-max">
          @if (e.citacion; as x) {
            <section class="seccion pila" aria-labelledby="t-cit"><h2 id="t-cit">Citación</h2>
              <dl class="datos renglones"><dt>Fecha</dt><dd>{{ x.fechaHora | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}</dd><dt>Lugar</dt><dd>{{ x.lugar }}</dd><dt>Tema</dt><dd>{{ x.tema }}</dd></dl></section>
          }
          <section class="seccion pila-8" aria-labelledby="t-doc"><h2 id="t-doc">Documentos</h2>
            <ul class="lista">@for (d of e.documentos; track d.id) { <li><div class="crece"><p>{{ d.tipo }}</p></div><button type="button" class="btn btn-secundario btn-pequeno" (click)="bajar(e, d)" [attr.aria-label]="'Descargar ' + d.tipo"><app-icono nombre="download" />Descargar</button></li> }</ul></section>
          <section class="seccion pila" aria-labelledby="t-dec"><h2 id="t-dec">Datos declarados</h2>
            <dl class="datos renglones">
              <dt>Carrera</dt><dd>{{ e.declarados.carrera }}</dd><dt>Semestre</dt><dd>{{ e.declarados.semestre }}</dd>
              <dt>Malla aprobada</dt><dd>{{ e.declarados.porcentajeMalla | number: '1.0-2' }} %</dd><dt>Calificación</dt><dd>{{ e.declarados.calificacion | number: '1.0-2' }}</dd>
            </dl></section>
        </div>
      </div>
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Postulación no disponible</h1></div></div>
      <div class="vacio"><p>No integras la comisión de esta postulación.</p><a class="btn btn-secundario" routerLink="/seleccion">Ver mis comisiones</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
})
export class PaginaEvaluacion {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiSeleccion);
  private readonly mensajes = inject(Mensajes);
  private readonly confirmacion = inject(Confirmacion);
  protected readonly envio = new Envio();
  protected readonly consulta = new Consulta(() => this.api.evaluacion(this.id()));

  constructor() { effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); }); }

  protected async noSePresento(e: EvaluacionDePostulacion): Promise<void> {
    const si = await this.confirmacion.pedir({
      titulo: 'Registrar inasistencia', mensaje: `${e.estudiante} quedará fuera del concurso de ${e.asignatura}.`, aviso: 'Recibirá un aviso.', irreversible: true, confirmar: 'No se presentó', peligro: true,
    });
    if (!si) return;
    void this.envio.hacer(this.api.inasistencia(e.id), (r) => { this.consulta.datos.set(r); this.mensajes.exito('Inasistencia registrada.'); });
  }

  protected bajar(e: EvaluacionDePostulacion, d: DocumentoDelPostulante): void {
    this.api.documento(e.id, d.id).subscribe({ next: (b) => descargar(b, d.nombre), error: (x) => this.mensajes.error(leerProblema(x).mensaje) });
  }
}
