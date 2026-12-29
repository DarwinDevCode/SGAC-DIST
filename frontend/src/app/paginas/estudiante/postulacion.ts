import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Consulta, Envio } from '../../api/consulta';
import { ApiPostulaciones } from '../../api/postulaciones';
import { leerProblema } from '../../api/problema';
import type { DocumentoPresentado } from '../../api/tipos';
import { descargar, tamano } from '../../ui/archivos';
import { Adjunto } from '../../ui/adjunto';
import { Campo } from '../../ui/campo';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { defEstado } from '../../ui/estados';
import { Etapas } from '../../ui/etapas';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { LineaTiempo } from '../../ui/linea-tiempo';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';
import { hoy } from '../../ui/plazos';

/** Estado, documentos e historial de una postulación propia (CU-17; RF-017), con el reemplazo de documentos observados (CU-18; RF-012) y el desistimiento (CU-19; RF-059). */
@Component({
  selector: 'app-postulacion',
  imports: [RouterLink, DatePipe, DecimalPipe, Insignia, Icono, Etapas, LineaTiempo, Espera, ErrorEnvio, Dialogo, Campo, Adjunto, FormsModule],
  template: `
    @if (consulta.datos(); as p) {
      <nav class="migas" aria-label="Ubicación"><a routerLink="/estudiante/postulaciones">Mis postulaciones</a> / <span aria-current="page">{{ p.asignatura }}</span></nav>
      <div class="encabezado-vista">
        <div>
          <div class="titulo-estado"><h1>{{ p.asignatura }}</h1><app-insignia [clave]="'postulacion.' + p.estado" /></div>
          <p class="subtitulo"><a [routerLink]="['/estudiante/convocatorias', p.idConvocatoria]">{{ p.convocatoria }}</a>@if (p.docente) { · {{ p.docente }} }</p>
        </div>
        @if (p.puedeDesistir) { <button type="button" class="btn btn-secundario peligro" (click)="abrir()">Desistir</button> }
      </div>
      <div class="pila">
        <section class="seccion" aria-label="Avance de la postulación">
          <app-etapas [estado]="p.estado" [enviadaEn]="p.enviadaEn" />
          @if (p.motivoEstado) { <p class="motivo-estado">Motivo: {{ p.motivoEstado }}</p> }
        </section>
        @if (p.resultado; as r) {
          <section class="seccion pila" aria-labelledby="t-res">
            <h2 id="t-res">Resultado</h2>
            <dl class="datos renglones"><dt>Puesto</dt><dd>{{ r.posicion }}</dd>
              @for (x of r.puntajes; track x.componente) { <dt>{{ x.componente }}</dt><dd>{{ x.puntaje | number: '1.2-2' }} de {{ x.maximo | number }}</dd> }
              <dt>Total</dt><dd><strong>{{ r.total | number: '1.2-2' }}</strong></dd></dl>
          </section>
        }
        @if (p.citacion; as x) {
          <section class="seccion pila" aria-labelledby="t-opo">
            <h2 id="t-opo">Oposición</h2>
            <dl class="datos renglones"><dt>Fecha</dt><dd>{{ x.fechaHora | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}</dd><dt>Lugar</dt><dd>{{ x.lugar }}</dd><dt>Tema</dt><dd>{{ x.tema }}</dd>
              <dt>Duración</dt><dd>{{ p.minutosExposicion }} minutos de exposición y {{ p.minutosPreguntas }} de preguntas</dd></dl>
          </section>
        }
        <div class="rejilla-principal">
          <section class="hoja" aria-labelledby="t-docs">
            <div class="hoja-cab"><h2 id="t-docs">Documentos</h2></div>
            <ul class="lista">
              @for (d of p.documentos; track d.id) {
                <li [class.corregir]="d.correccion">
                  <div class="crece"><p class="fuerte">{{ d.tipo }}</p><p class="texto-sec pequeno archivo">{{ d.nombre }} ({{ tamano(d.tamano) }})</p>
                    @if (d.observacion) { <p class="observacion">{{ d.observacion }}</p> }</div>
                  <div class="fila"><app-insignia [clave]="'documento.' + d.estado" />
                    <button type="button" class="btn btn-texto btn-pequeno" (click)="bajar(d)" [attr.aria-label]="'Descargar ' + d.tipo"><app-icono nombre="download" /></button></div>
                  @if (d.correccion; as c) {
                    <div class="pila-8 correccion">
                      <app-adjunto [para]="'corregido-' + d.id" etiqueta="Documento corregido" [formatos]="c.formatos" [maximoMb]="c.tamanoMaximoKb / 1024" [archivo]="elegido(d)"
                                   [error]="corregido()?.documento === d.id ? reemplazo.campos()['archivo'] : ''" (elegido)="elegir(d, $event)" />
                      @if (elegido(d)) {
                        <app-error-envio [error]="reemplazo.error()" />
                        <button type="button" class="btn btn-primario btn-pequeno" [disabled]="reemplazo.enviando()" (click)="reemplazar()">Enviar documento corregido</button>
                      }
                    </div>
                  }
                </li>
              }
            </ul>
          </section>
          <div class="pila contenido-max">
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
            <section class="seccion pila" aria-labelledby="t-hist">
              <h2 id="t-hist">Historial</h2>
              <app-linea-tiempo [entradas]="historial()" />
            </section>
          </div>
        </div>
      </div>
      <app-dialogo titulo="Desistir de la postulación" [abierto]="desistiendo()" (cerrar)="desistiendo.set(false)">
        <app-error-envio [error]="envio.error()" />
        <p>Tu postulación a <strong>{{ p.asignatura }}</strong> saldrá del concurso.{{ abierta() ? ' Podrás volver a postular mientras la inscripción siga abierta.' : '' }}</p>
        <p class="fuerte">Esta acción no se puede deshacer.</p>
        <app-campo para="motivo" etiqueta="Motivo (opcional)" [opcional]="true" [error]="envio.campos()['motivo']"><textarea id="motivo" name="motivo" maxlength="500" [(ngModel)]="motivo"></textarea></app-campo>
        <ng-container pie>
          <button type="button" class="btn btn-secundario" (click)="desistiendo.set(false)">Cancelar</button>
          <button type="button" class="btn btn-peligro" [disabled]="envio.enviando()" (click)="desistir()">Desistir</button>
        </ng-container>
      </app-dialogo>
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Postulación no disponible</h1></div></div>
      <div class="vacio"><p>Esta postulación no existe o no puedes verla.</p><a class="btn btn-secundario" routerLink="/estudiante/postulaciones">Ver mis postulaciones</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .motivo-estado { margin-top: var(--e4); font-size: var(--t-dato); }
    .corregir { flex-wrap: wrap; }
    .correccion { flex: 1 1 100%; align-items: flex-start; }
    .correccion app-adjunto, .correccion app-error-envio { width: 100%; }
    .archivo { overflow-wrap: anywhere; }
    .observacion { margin-top: 6px; padding: 8px 12px; background: var(--aviso-50); border-radius: var(--radio); font-size: var(--t-dato); }
  `,
})
export class PaginaPostulacion {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiPostulaciones);
  private readonly mensajes = inject(Mensajes);
  protected readonly consulta = new Consulta(() => this.api.obtener(this.id()));
  protected readonly historial = computed(() => (this.consulta.datos()?.historial ?? []).map((h) => ({ fecha: h.fecha, operacion: defEstado('postulacion.' + h.estado).etiqueta, detalle: '', autor: '' })));
  protected readonly tamano = tamano;
  protected readonly envio = new Envio();
  protected readonly reemplazo = new Envio();
  protected readonly corregido = signal<{ documento: number; archivo: File } | null>(null);
  protected readonly desistiendo = signal(false);
  protected readonly abierta = computed(() => (this.consulta.datos()?.inscripcionHasta ?? '') >= hoy());
  protected motivo = '';

  constructor() { effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); }); }

  protected elegido(d: DocumentoPresentado): { nombre: string; tamano: number } | null {
    const c = this.corregido();
    return c?.documento === d.id ? { nombre: c.archivo.name, tamano: c.archivo.size } : null;
  }

  protected elegir(d: DocumentoPresentado, archivo: File): void {
    this.reemplazo.limpiar();
    this.corregido.set({ documento: d.id, archivo });
  }

  protected reemplazar(): void {
    const c = this.corregido();
    if (!c) return;
    void this.reemplazo.hacer(this.api.reemplazar(Number(this.id()), c.documento, c.archivo), (p) => {
      this.consulta.datos.set(p);
      this.corregido.set(null);
      this.mensajes.exito('Documento enviado a revisión.');
    });
  }

  protected abrir(): void {
    this.envio.limpiar();
    this.desistiendo.set(true);
  }

  protected desistir(): void {
    void this.envio.hacer(this.api.desistir(Number(this.id()), this.motivo), (p) => {
      this.consulta.datos.set(p);
      this.desistiendo.set(false);
      this.mensajes.exito('Desististe de la postulación.');
    });
  }

  protected bajar(d: DocumentoPresentado): void {
    this.api.documento(Number(this.id()), d.id).subscribe({
      next: (contenido) => descargar(contenido, d.nombre),
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
