import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta, Envio } from '../../api/consulta';
import type { Informe } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Confirmacion } from '../../ui/confirmacion';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';
import { Observar } from './observar';

/** Informe de labores: el ayudante lo escribe y lo corrige; el docente lo aprueba u observa (CU-38 y CU-39). */
@Component({
  selector: 'app-pagina-informe',
  imports: [FormsModule, RouterLink, DatePipe, DecimalPipe, Campo, ErrorEnvio, Espera, Icono, Insignia, Observar],
  template: `
    @if (!id()) {
      <nav class="migas" aria-label="Ubicación"><a [routerLink]="ayudantia()" [queryParams]="{ ver: 'informes' }">Mi ayudantía</a> / <span aria-current="page">Informe de labores</span></nav>
      @if (periodo(); as p) {
        <div class="encabezado-vista"><div><h1>Informe de labores</h1><p class="subtitulo">Del {{ p.desde | date: 'dd/MM/yyyy' }} al {{ p.hasta | date: 'dd/MM/yyyy' }}</p></div></div>
        @if (p.sinAprobar) { <div class="franja tono-aviso"><app-icono nombre="triangle-alert" /><p>{{ p.sinAprobar === 1 ? 'Falta 1 actividad por validar. Se incluirá si tu docente la aprueba.' : 'Faltan ' + p.sinAprobar + ' actividades por validar. Se incluirán las que tu docente apruebe.' }}</p></div> }
        <form class="seccion pila formulario" (ngSubmit)="enviar(p.desde)">
          <app-error-envio [error]="envio.error() || envio.campos()['desde'] || ''" />
          <p>Incluye {{ p.aprobadas }} {{ p.aprobadas === 1 ? 'actividad validada' : 'actividades validadas' }}, {{ p.horas | number: '1.0-2' }} horas.</p>
          <app-campo para="i-res" etiqueta="Resumen y novedades" [error]="envio.campos()['resumen']"><textarea id="i-res" name="resumen" rows="10" maxlength="5000" [(ngModel)]="resumen"></textarea></app-campo>
          <div class="fila"><button type="submit" class="btn btn-primario" [disabled]="envio.enviando()">Enviar al docente</button><a class="btn btn-secundario" [routerLink]="ayudantia()" [queryParams]="{ ver: 'informes' }">Cancelar</a></div>
        </form>
      } @else if (periodos.datos()) { <div class="vacio"><p>No hay un informe por escribir de ese período.</p></div> }
      @else { <app-espera [consulta]="periodos" /> }
    } @else if (consulta.datos(); as f) {
      <nav class="migas" aria-label="Ubicación"><a [routerLink]="ayudantia()" [queryParams]="{ ver: 'informes' }">{{ docente ? f.estudiante : f.asignatura }}</a> / <span aria-current="page">Informe de labores</span></nav>
      <div class="encabezado-vista"><div><div class="titulo-estado"><h1>Informe de labores</h1><app-insignia [clave]="'informe.' + f.estado" /></div>
        <p class="subtitulo">{{ docente ? f.estudiante + ' · ' : '' }}{{ f.asignatura }} · Del {{ f.desde | date: 'dd/MM/yyyy' }} al {{ f.hasta | date: 'dd/MM/yyyy' }}</p></div></div>
      @if (f.observacion) { <div class="franja tono-aviso"><app-icono nombre="message-square-warning" /><div><p class="fuerte">{{ f.estado === 'ENVIADO' ? 'Observación anterior' : 'Observación' }}</p><p>{{ f.observacion }}</p></div></div> }
      <section class="seccion pila" aria-labelledby="t-res">
        <h2 id="t-res">Resumen y novedades</h2>
        @if (f.editable) {
          <form class="pila" (ngSubmit)="corregir(f)">
            <app-error-envio [error]="envio.error()" />
            <app-campo para="i-res" etiqueta="Corrige lo observado" [error]="envio.campos()['resumen']"><textarea id="i-res" name="resumen" rows="10" maxlength="5000" [(ngModel)]="resumen"></textarea></app-campo>
            <div><button type="submit" class="btn btn-primario" [disabled]="envio.enviando()">Enviar otra vez</button></div>
          </form>
        } @else { <p class="resumen">{{ f.resumen }}</p> }
        <p class="texto-sec pequeno">Enviado el {{ f.enviadoEn | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}@if (f.revisor) {. Revisado por {{ f.revisor }}, {{ f.revisadoEn | date: 'dd/MM/yyyy' : '-0500' }} }</p>
      </section>
      <section class="hoja" aria-labelledby="t-inc">
        <div class="hoja-cab"><h2 id="t-inc">Actividades incluidas</h2><p class="texto-sec">{{ f.horas | number: '1.0-2' }} horas</p></div>
        @if (f.sinAprobar && f.estado !== 'APROBADO') { <p class="nota">{{ f.sinAprobar === 1 ? 'Hay 1 actividad del período sin aprobar.' : 'Hay ' + f.sinAprobar + ' actividades del período sin aprobar.' }} {{ f.sinAprobar === 1 ? 'No se cuenta mientras no se apruebe.' : 'No se cuentan mientras no se aprueben.' }}</p> }
        @if (f.actividades.length) {
          <div class="tabla-contenedor">
            <table class="tabla tabla-tarjetas">
              <caption class="sr-only">Actividades incluidas en el informe</caption>
              <thead><tr><th scope="col">Actividad</th><th scope="col">Fecha</th><th scope="col">Horario</th><th scope="col" class="num">Horas</th></tr></thead>
              <tbody>
                @for (a of f.actividades; track a.id) {
                  <tr><th scope="row"><a [routerLink]="[ayudantia(), 'actividades', a.id]">{{ a.tema }}</a><span class="sub">{{ a.tipo }}</span></th><td data-etiqueta="Fecha">{{ a.fecha | date: 'dd/MM/yyyy' }}</td>
                    <td data-etiqueta="Horario">{{ a.horaInicio }} a {{ a.horaFin }}</td><td data-etiqueta="Horas" class="num">{{ a.horas | number: '1.0-2' }}</td></tr>
                }
              </tbody>
            </table>
          </div>
        } @else { <div class="vacio"><p>No hay actividades validadas en este período.</p></div> }
      </section>
      @if (docente && f.estado === 'ENVIADO') {
        <div>
          @if (!observando()) { <app-error-envio [error]="envio.error()" /> }
          <div class="fila">
            <button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="aprobar(f)">Aprobar informe</button>
            <button type="button" class="btn btn-secundario" [disabled]="envio.enviando()" (click)="envio.limpiar(); observando.set(true)">Observar</button>
          </div>
          <p class="texto-sec">Un informe aprobado ya no se puede cambiar.</p>
        </div>
        <app-observar titulo="Observar el informe" [abierto]="observando()" [envio]="envio" (observar)="revisar(f, 'OBSERVADO', $event)" (cerrar)="observando.set(false)" />
      }
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Informe no disponible</h1></div></div>
      <div class="vacio"><p>Este informe no existe o no puedes verlo.</p></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .franja { margin-bottom: var(--e4); }
    .resumen { white-space: pre-line; overflow-wrap: anywhere; max-width: 80ch; }
    .nota { padding: 12px var(--hoja) 0; }
  `,
})
export class PaginaInforme {
  readonly idAyudantia = input('', { transform: textoDeRuta });
  readonly id = input('', { transform: textoDeRuta });
  /** Primer día del período del que se escribe. */
  readonly desde = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiAyudantias);
  private readonly mensajes = inject(Mensajes);
  private readonly confirmacion = inject(Confirmacion);
  private readonly router = inject(Router);
  protected readonly docente = this.router.url.startsWith('/docente/');
  protected readonly consulta = new Consulta(() => this.api.informe(this.id()));
  protected readonly periodos = new Consulta(() => this.api.periodosDeInforme(+this.idAyudantia()));
  protected readonly periodo = computed(() => this.periodos.datos()?.periodos.find((p) => p.desde === this.desde() && p.terminado && !p.idInforme));
  protected readonly envio = new Envio();
  protected readonly observando = signal(false);
  protected resumen = '';

  constructor() {
    effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); else if (this.idAyudantia()) untracked(() => this.periodos.cargar()); });
    effect(() => { this.resumen = this.consulta.datos()?.resumen ?? ''; });
  }

  protected ayudantia(): string { return `/${this.docente ? 'docente' : 'estudiante'}/ayudantias/${this.idAyudantia()}`; }

  protected enviar(desde: string): void {
    void this.envio.hacer(this.api.enviarInforme(+this.idAyudantia(), desde, this.resumen), (f) => {
      this.mensajes.exito('Informe enviado.');
      void this.router.navigate([this.ayudantia(), 'informes', f.id], { replaceUrl: true });
    });
  }
  protected corregir(f: Informe): void {
    void this.envio.hacer(this.api.corregirInforme(f.id, this.resumen, f.revision), (g) => { this.consulta.datos.set(g); this.mensajes.exito('Informe enviado.'); });
  }
  /** Con actividades por validar no se pregunta: el servidor explica qué falta. */
  protected async aprobar(f: Informe): Promise<void> {
    const pregunta = f.observadas > 0 && f.sinAprobar === f.observadas;
    if (pregunta && !(await this.confirmacion.pedir({
      titulo: 'Aprobar el informe', confirmar: 'Aprobar informe',
      mensaje: f.observadas === 1 ? 'Hay 1 actividad observada en este período. Si apruebas ahora, no se sumará.' : `Hay ${f.observadas} actividades observadas en este período. Si apruebas ahora, no se sumarán.`,
    }))) return;
    await this.revisar(f, 'APROBADO');
    if (this.envio.error()) this.consulta.cargar(); // pudo cambiar la cantidad que se confirma
  }
  protected async revisar(f: Informe, decision: 'APROBADO' | 'OBSERVADO', observacion: string | null = null): Promise<void> {
    await this.envio.hacer(this.api.revisarInforme(f.id, { decision, observacion, observadas: decision === 'APROBADO' ? f.observadas : null, revision: f.revision }), (g) => {
      this.observando.set(false);
      this.consulta.datos.set(g);
      this.mensajes.exito(decision === 'APROBADO' ? 'Informe aprobado.' : 'Informe observado.');
    });
  }
}
