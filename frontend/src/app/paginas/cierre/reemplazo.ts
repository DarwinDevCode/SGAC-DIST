import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta, Envio } from '../../api/consulta';
import { leerProblema } from '../../api/problema';
import type { CandidatoDeReemplazo, Reemplazos } from '../../api/tipos';
import { Adjunto } from '../../ui/adjunto';
import { descargar } from '../../ui/archivos';
import { Campo } from '../../ui/campo';
import { Confirmacion } from '../../ui/confirmacion';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';

/** Orden en que se ofrece el cupo liberado (CU-32; RF-036, RN-17). Solo se designa a quien le toca; si no acepta o no puede, se registra el motivo y sigue el próximo. */
@Component({
  selector: 'app-reemplazo',
  imports: [FormsModule, RouterLink, DatePipe, DecimalPipe, Adjunto, Campo, Dialogo, ErrorEnvio, Espera, Insignia],
  template: `
    @if (consulta.datos(); as d) {
      <nav class="migas" aria-label="Ubicación"><a routerLink="/coordinador/ayudantias">Ayudantías</a> / <a [routerLink]="['/coordinador/ayudantias', id()]" [queryParams]="{ ver: 'cierre' }">{{ d.estudiante }}</a> / <span aria-current="page">Reemplazo</span></nav>
      <div class="encabezado-vista"><div><h1>Orden de reemplazo</h1><p class="subtitulo">{{ d.asignatura }} · {{ d.convocatoria }}</p></div></div>
      @if (d.candidatos.length) {
        @if (d.impedimento) { <p class="nota">{{ d.impedimento }}</p> }
        @else if (!hayTurno()) { <p class="nota">Ya no queda nadie disponible en este concurso.</p> }
        @else { <p class="nota">El cupo se ofrece por orden de la calificación final. Si a quien le toca no acepta o no puede, registra el motivo para pasar al siguiente.</p> }
        <div class="hoja"><div class="tabla-contenedor">
          <table class="tabla tabla-tarjetas">
            <caption class="sr-only">Candidatos por orden de la calificación final</caption>
            <thead><tr><th scope="col" class="num">Puesto</th><th scope="col">Estudiante</th><th scope="col" class="num">Puntaje</th><th scope="col">Situación</th><th scope="col"><span class="sr-only">Acciones</span></th></tr></thead>
            <tbody>
              @for (c of d.candidatos; track c.idPostulacion) {
                <tr>
                  <td data-etiqueta="Puesto" class="num">{{ c.posicion }}</td>
                  <th scope="row">{{ c.estudiante }}
                    @if (c.impedimento) { <span class="sub">{{ c.impedimento }}</span> }
                    @if (c.descarte; as x) {
                      <span class="sub motivo">{{ x.motivo }}</span><span class="sub">{{ x.registradoPor }}, {{ x.registradoEn | date: 'dd/MM/yyyy' : '-0500' }}</span>
                      @if (x.respaldo) { <button type="button" class="btn-enlace" (click)="bajar(c.idPostulacion, x.respaldo)">{{ x.respaldo }}</button> }
                    }
                  </th>
                  <td data-etiqueta="Puntaje" class="num">{{ c.puntaje | number: '1.2-2' }}</td>
                  <td data-etiqueta="Situación"><app-insignia [clave]="'candidato.' + c.situacion" /></td>
                  <td class="acciones">
                    @if (!d.impedimento && c.situacion === 'SIGUIENTE') {
                      <div class="fila"><a class="btn btn-primario btn-pequeno" [routerLink]="[c.idPostulacion]" [attr.aria-label]="'Designar a ' + c.estudiante">Designar</a>
                        <button type="button" class="btn btn-secundario btn-pequeno" (click)="abrir(c)">No acepta o no puede</button></div>
                    } @else if (!d.impedimento && c.descarte) { <button type="button" class="btn btn-texto btn-pequeno" [disabled]="envio.enviando()" (click)="restituir(c)" [attr.aria-label]="'Deshacer el registro de ' + c.estudiante">Deshacer</button> }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div></div>
      } @else { <div class="vacio"><p>Nadie más alcanzó el puntaje mínimo en este concurso.</p><a class="btn btn-secundario" [routerLink]="['/coordinador/ayudantias', id()]">Volver a la ayudantía</a></div> }

      <app-dialogo titulo="Pasar al siguiente candidato" [abierto]="!!elegido()" (cerrar)="elegido.set(null)">
        @if (elegido(); as c) {
          <app-error-envio [error]="envio.error()" />
          <p>El cupo le tocará al siguiente en la calificación final.</p>
          <app-campo para="r-mot" [etiqueta]="'Por qué ' + c.estudiante + ' no ocupará el cupo'" [error]="envio.campos()['motivo']"><textarea id="r-mot" maxlength="500" [(ngModel)]="motivo"></textarea></app-campo>
          <app-adjunto para="r-arc" etiqueta="Documento" [formatos]="['PDF', 'JPG', 'PNG']" [maximoMb]="5" [opcional]="true" [archivo]="adjunto()" [error]="envio.campos()['archivo']" (elegido)="archivo.set($event)" (quitado)="archivo.set(null)" />
        }
        <ng-container pie><button type="button" class="btn btn-secundario" (click)="elegido.set(null)">Cancelar</button><button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="descartar()">Registrar</button></ng-container>
      </app-dialogo>
    } @else if (consulta.estadoError() === 404 || consulta.estadoError() === 409) {
      <div class="encabezado-vista"><div><h1>Orden de reemplazo</h1></div></div>
      <div class="vacio"><p>{{ consulta.error() }}</p><a class="btn btn-secundario" routerLink="/coordinador/ayudantias">Ver ayudantías</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `.nota { margin-bottom: var(--e4); max-width: 75ch; } .motivo { white-space: pre-line; overflow-wrap: anywhere; }`,
})
export class Reemplazo {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiAyudantias);
  private readonly mensajes = inject(Mensajes);
  private readonly confirmacion = inject(Confirmacion);
  protected readonly consulta = new Consulta(() => this.api.reemplazos(this.id()));
  protected readonly envio = new Envio();
  protected readonly elegido = signal<CandidatoDeReemplazo | null>(null);
  protected readonly archivo = signal<File | null>(null);
  protected readonly adjunto = computed(() => { const a = this.archivo(); return a && { nombre: a.name, tamano: a.size }; });
  protected readonly hayTurno = computed(() => !!this.consulta.datos()?.candidatos.some((c) => c.situacion === 'SIGUIENTE'));
  protected motivo = '';

  constructor() { effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); }); }

  protected abrir(c: CandidatoDeReemplazo): void { this.envio.limpiar(); this.motivo = ''; this.archivo.set(null); this.elegido.set(c); }
  protected descartar(): void {
    void this.envio.hacer(this.api.descartarCandidato(+this.id(), this.elegido()!.idPostulacion, this.motivo, this.archivo()), (d) => { this.elegido.set(null); this.listo(d, 'Motivo registrado.'); });
  }

  /** Solo mientras el cupo está libre. */
  protected async restituir(c: CandidatoDeReemplazo): Promise<void> {
    if (!(await this.confirmacion.pedir({ titulo: 'Deshacer el registro', mensaje: `${c.estudiante} recupera su lugar en el orden y se borra el motivo registrado.`, confirmar: 'Deshacer' }))) return;
    this.api.restituirCandidato(+this.id(), c.idPostulacion).subscribe({ next: (d) => this.listo(d, 'Registro deshecho.'), error: (e) => { this.mensajes.error(leerProblema(e).mensaje); this.consulta.cargar(); } });
  }

  protected bajar(idPostulacion: number, nombre: string): void {
    this.api.respaldoDeDescarte(+this.id(), idPostulacion).subscribe({ next: (b) => descargar(b, nombre), error: (e) => this.mensajes.error(leerProblema(e).mensaje) });
  }

  private listo(d: Reemplazos, mensaje: string): void { this.consulta.datos.set(d); this.mensajes.exito(mensaje); }
}
