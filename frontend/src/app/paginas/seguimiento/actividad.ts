import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta, Envio } from '../../api/consulta';
import { leerProblema } from '../../api/problema';
import type { Actividad, SesionPlanificada } from '../../api/tipos';
import { descargar, tamano } from '../../ui/archivos';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';
import { FormActividad } from './form-actividad';
import { Observar } from './observar';

/** Una actividad: el ayudante la registra y la corrige; el docente la valida (CU-35 y CU-36). */
@Component({
  selector: 'app-pagina-actividad',
  imports: [RouterLink, DatePipe, DecimalPipe, ErrorEnvio, Espera, FormActividad, Icono, Insignia, Observar],
  template: `
    @if (!id()) {
      <nav class="migas" aria-label="Ubicación"><a [routerLink]="ayudantia()">Mi ayudantía</a> / <span aria-current="page">Registrar actividad</span></nav>
      <div class="encabezado-vista"><div><h1>Registrar actividad</h1></div></div>
      @if (!sesion() || planificada()) { <app-form-actividad [ayudantia]="+idAyudantia()" [sesion]="planificada()" (guardada)="registrada()" (cancelada)="volver()" /> }
    } @else if (consulta.datos(); as a) {
      <nav class="migas" aria-label="Ubicación"><a [routerLink]="ayudantia()">{{ docente ? a.estudiante : a.asignatura }}</a> / <span aria-current="page">Actividad</span></nav>
      <div class="encabezado-vista">
        <div><div class="titulo-estado"><h1>{{ a.tema }}</h1><app-insignia [clave]="'actividad.' + a.estado" /></div>
          <p class="subtitulo">{{ docente ? a.estudiante + ' · ' + a.asignatura : a.asignatura }}</p></div>
        @if (a.editable && !editando()) { <button type="button" class="btn" [class.btn-primario]="a.estado === 'OBSERVADA'" [class.btn-secundario]="a.estado !== 'OBSERVADA'" (click)="editando.set(true)">Corregir</button> }
      </div>
      @if (a.observacion) { <div class="franja tono-aviso"><app-icono nombre="message-square-warning" /><div><p class="fuerte">{{ a.estado === 'PENDIENTE' ? 'Observación anterior' : 'Observación' }}</p><p>{{ a.observacion }}</p></div></div> }
      @if (a.cierre) { <div class="franja tono-aviso"><app-icono nombre="triangle-alert" /><p>{{ a.cierre }}</p></div> }
      @if (editando()) { <app-form-actividad [ayudantia]="a.idAyudantia" [actividad]="a" (guardada)="corregida($event)" (cancelada)="editando.set(false)" /> }
      @else {
        <div class="rejilla-mitades">
          <section class="seccion pila" aria-labelledby="t-act">
            <h2 id="t-act">Datos</h2>
            <dl class="datos renglones">
              <dt>Fecha</dt><dd>{{ a.fecha | date: 'dd/MM/yyyy' }}</dd>
              <dt>Horario</dt><dd>{{ a.horaInicio }} a {{ a.horaFin }}, {{ a.horas | number: '1.0-2' }} h</dd>
              <dt>Tipo</dt><dd>{{ a.tipo }}</dd>
              <dt>Modalidad</dt><dd>{{ a.modalidad === 'VIRTUAL' ? 'Virtual' : 'Presencial' }}</dd>
              @if (a.numAsistentes !== null) { <dt>Asistentes</dt><dd>{{ a.numAsistentes }}</dd> }
              <dt>Registrada</dt><dd>{{ a.registradaEn | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}</dd>
              @if (a.revisor) { <dt>Revisada por</dt><dd>{{ a.revisor }}, {{ a.revisadaEn | date: 'dd/MM/yyyy' : '-0500' }}</dd> }
            </dl>
            @if (a.descripcion) { <p class="descripcion">{{ a.descripcion }}</p> }
          </section>
          <section class="hoja" aria-labelledby="t-evi">
            <div class="hoja-cab"><h2 id="t-evi">Evidencias</h2></div>
            @if (a.evidencias.length) {
              <ul class="lista">
                @for (e of a.evidencias; track e.id) {
                  <li><div class="crece archivo">{{ e.nombre }} <span class="texto-sec pequeno">{{ tamano(e.tamano) }}</span></div>
                    <button type="button" class="btn btn-secundario btn-pequeno" (click)="bajar(a.id, e.id, e.nombre)" [attr.aria-label]="'Descargar ' + e.nombre"><app-icono nombre="download" />Descargar</button></li>
                }
              </ul>
            } @else { <div class="vacio"><p>No adjuntó evidencias.</p></div> }
          </section>
        </div>
      }
      @if (docente && a.estado === 'PENDIENTE') {
        <div class="acciones">
          @if (!observando()) { <app-error-envio [error]="envio.error()" /> }
          <div class="fila">
            <button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="revisar(a, 'APROBADA')">Aprobar</button>
            <button type="button" class="btn btn-secundario" [disabled]="envio.enviando()" (click)="envio.limpiar(); observando.set(true)">Observar</button>
          </div>
          <p class="texto-sec">Una actividad aprobada ya no se puede cambiar.</p>
        </div>
        <app-observar titulo="Observar la actividad" [abierto]="observando()" [envio]="envio" (observar)="revisar(a, 'OBSERVADA', $event)" (cerrar)="observando.set(false)" />
      }
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Actividad no disponible</h1></div></div>
      <div class="vacio"><p>Esta actividad no existe o no puedes verla.</p></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .franja { margin-bottom: var(--e4); }
    .descripcion { white-space: pre-line; overflow-wrap: anywhere; }
    .archivo { overflow-wrap: anywhere; }
    .acciones { margin-top: var(--e4); }
  `,
})
export class PaginaActividad {
  readonly idAyudantia = input('', { transform: textoDeRuta });
  readonly id = input('', { transform: textoDeRuta });
  /** La planificada de la que parte y su día. */
  readonly sesion = input('', { transform: textoDeRuta });
  readonly dia = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiAyudantias);
  private readonly mensajes = inject(Mensajes);
  private readonly router = inject(Router);
  protected readonly docente = this.router.url.startsWith('/docente/');
  protected readonly consulta = new Consulta(() => this.api.actividad(this.id()));
  protected readonly envio = new Envio();
  protected readonly planificada = signal<SesionPlanificada | null>(null);
  protected readonly editando = signal(false);
  protected readonly observando = signal(false);
  protected readonly tamano = tamano;

  constructor() {
    effect(() => {
      if (this.id()) untracked(() => this.consulta.cargar());
      else if (this.sesion()) untracked(() => this.buscarPlanificada());
    });
  }

  protected ayudantia(): string { return `/${this.docente ? 'docente' : 'estudiante'}/ayudantias/${this.idAyudantia()}`; }
  protected volver(): void { void this.router.navigate([this.ayudantia()], { queryParams: this.sesion() ? { ver: 'planificacion' } : {} }); }

  protected registrada(): void {
    this.mensajes.exito('Actividad registrada. Tu docente la validará.');
    this.volver();
  }
  protected corregida(a: Actividad): void {
    this.editando.set(false);
    this.consulta.datos.set(a);
    this.mensajes.exito('Corrección enviada.');
  }

  protected revisar(a: Actividad, decision: 'APROBADA' | 'OBSERVADA', observacion: string | null = null): void {
    void this.envio.hacer(this.api.revisarActividades({ actividades: [{ id: a.id, revision: a.revision }], decision, observacion }), () => {
      this.observando.set(false);
      this.consulta.cargar();
      this.mensajes.exito(decision === 'APROBADA' ? 'Actividad aprobada.' : 'Actividad observada.');
    });
  }

  protected bajar(id: number, idArchivo: number, nombre: string): void {
    this.api.evidencia(id, idArchivo).subscribe({ next: (c) => descargar(c, nombre), error: (e) => this.mensajes.error(leerProblema(e).mensaje) });
  }

  private buscarPlanificada(): void {
    this.api.planificacion(+this.idAyudantia(), this.dia()).subscribe({
      next: (s) => {
        const x = s.sesiones.find((y) => y.id === +this.sesion() && !y.registrada);
        if (x) this.planificada.set(x);
        else { this.mensajes.error('Esa actividad planificada ya se registró o cambió.'); this.volver(); }
      },
      error: (e) => { this.mensajes.error(leerProblema(e).mensaje); this.volver(); },
    });
  }
}
