import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, untracked } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { Consulta } from '../../api/consulta';
import { ApiRevision } from '../../api/revision';
import { Sesion } from '../../sesion/sesion';
import { Correcciones } from '../../ui/correcciones';
import { Espera } from '../../ui/espera';
import { Insignia } from '../../ui/insignia';
import { textoDeRuta } from '../../ui/parametro';
import { Admision } from './admision';
import { Aval } from './aval';
import { DocumentosRevision } from './documentos';

/** Una postulación, vista por quien la revisa. El docente registra su aval; el coordinador revisa los documentos, verifica los requisitos y decide la admisión (CU-20 a CU-22). */
@Component({
  selector: 'app-revision-postulacion',
  imports: [RouterLink, DatePipe, DecimalPipe, Insignia, Espera, DocumentosRevision, Aval, Admision, Correcciones],
  template: `
    @if (consulta.datos(); as p) {
      <nav class="migas" aria-label="Ubicación"><a [routerLink]="lista">Postulaciones</a> / <span aria-current="page">{{ p.estudiante }}</span></nav>
      <div class="encabezado-vista">
        <div>
          <div class="titulo-estado"><h1>{{ p.estudiante }}</h1><app-insignia [clave]="'postulacion.' + p.estado" /></div>
          <p class="subtitulo">{{ p.asignatura }} · {{ p.convocatoria }}</p>
        </div>
      </div>
      <div class="rejilla-principal">
        <div class="pila contenido-max">
          <app-documentos-revision [postulacion]="p" [editable]="coordina() && p.estado === 'ENVIADA'" (guardada)="consulta.datos.set($event)" />
          @if (coordina()) { <app-admision [postulacion]="p" [editable]="p.estado === 'ENVIADA'" (guardada)="consulta.datos.set($event)" /> }
          <app-correcciones [correcciones]="p.correcciones" />
        </div>
        <div class="pila contenido-max">
          <app-aval [postulacion]="p" [editable]="!coordina() && p.estado === 'ENVIADA'" (guardada)="consulta.datos.set($event)" />
          <section class="seccion pila" aria-labelledby="t-dec">
            <h2 id="t-dec">Datos declarados</h2>
            <dl class="datos renglones">
              <dt>Carrera</dt><dd>{{ p.declarados.carrera }}</dd>
              <dt>Semestre</dt><dd>{{ p.declarados.semestre }}</dd>
              <dt>Malla aprobada</dt><dd>{{ p.declarados.porcentajeMalla | number: '1.0-2' }} %</dd>
              <dt>Calificación</dt><dd>{{ p.declarados.calificacion | number: '1.0-2' }}</dd>
              <dt>Horas semanales</dt><dd>{{ p.declarados.horasDisponibles | number: '1.0-1' }} h</dd>
              <dt>Práctica laboral</dt><dd>{{ p.declarados.practicaLaboral ? 'Sí' : 'No' }}</dd>
            </dl>
          </section>
          <section class="seccion pila" aria-labelledby="t-env">
            <h2 id="t-env">Postulación</h2>
            <dl class="datos renglones">
              <dt>Correo</dt><dd class="correo">{{ p.correo }}</dd>
              <dt>Enviada</dt><dd>{{ p.enviadaEn | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}</dd>
              <dt>Fin de la inscripción</dt><dd>{{ p.inscripcionHasta | date: 'dd/MM/yyyy' }}</dd>
              @if (coordina()) { <dt>Docente</dt><dd>{{ p.docente ?? 'Sin asignar' }}</dd> }
              @if (p.motivoEstado) { <dt>Motivo</dt><dd>{{ p.motivoEstado }}</dd> }
            </dl>
          </section>
        </div>
      </div>
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Postulación no disponible</h1></div></div>
      <div class="vacio"><p>Esta postulación no existe o no puedes verla.</p><a class="btn btn-secundario" [routerLink]="lista">Ver postulaciones</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `.correo { overflow-wrap: anywhere; }`,
})
export class RevisionPostulacion {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiRevision);
  private readonly sesion = inject(Sesion);
  protected readonly lista = `/${inject(Router).url.split('/')[1]}/postulaciones`;
  protected readonly coordina = computed(() => this.sesion.rol()?.rol === 'COORDINADOR');
  protected readonly consulta = new Consulta(() => this.api.obtener(this.id()));

  constructor() { effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); }); }
}
