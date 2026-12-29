import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Consulta, Envio } from '../../api/consulta';
import { ApiConvocatorias } from '../../api/convocatorias';
import { ApiPostulaciones } from '../../api/postulaciones';
import { Adjunto } from '../../ui/adjunto';
import { tamano } from '../../ui/archivos';
import { Campo } from '../../ui/campo';
import { Confirmacion } from '../../ui/confirmacion';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Mensajes } from '../../ui/mensajes';
import { decimales, leerNumero } from '../../ui/numeros';
import { textoDeRuta } from '../../ui/parametro';
import { Pasos } from '../../ui/pasos';

const campoDocumento = (id: number): string => `documentos[${id}]`;

/** Postular a una asignatura en tres pasos (CU-16; RF-011 a RF-013). */
@Component({
  selector: 'app-postular',
  imports: [RouterLink, FormsModule, DatePipe, DecimalPipe, Pasos, Campo, Adjunto, Icono, Espera, ErrorEnvio],
  template: `
    @if (noDisponible()) {
      <div class="encabezado-vista"><div><h1>Asignatura no disponible</h1></div></div>
      <div class="vacio"><p>La asignatura no está en una convocatoria publicada.</p><a class="btn btn-secundario" routerLink="/estudiante/convocatorias">Ver convocatorias</a></div>
    } @else if (!convocatoria.datos()) { <app-espera [consulta]="convocatoria" />
    } @else if (!condiciones.datos()) { <app-espera [consulta]="condiciones" />
    } @else {
      @let c = convocatoria.datos()!;
      @let o = oferta()!;
      <nav class="migas" aria-label="Ubicación"><a routerLink="/estudiante/convocatorias">Convocatorias</a> / <a [routerLink]="['/estudiante/convocatorias', c.id]">{{ c.nombre }}</a> / <span aria-current="page">Postular</span></nav>
      <div class="encabezado-vista"><div><h1>Postular a {{ o.asignatura }}</h1></div></div>
      @if (condiciones.datos()!.motivo; as motivo) {
        <div class="franja tono-error" role="alert"><app-icono nombre="circle-x" /><p>{{ motivo }}@if (condiciones.datos()!.idPostulacion; as mia) {&ngsp;<a [routerLink]="['/estudiante/postulaciones', mia]">Ver mi postulación</a> }</p></div>
      } @else {
        <div class="rejilla-principal">
          <form class="hoja" (submit)="$event.preventDefault()" novalidate>
            <app-pasos [pasos]="['Datos académicos', 'Documentos', 'Revisión']" [actual]="paso()" />
            <div class="hoja-cuerpo pila">
              <app-error-envio [error]="envio.error()" />
              @switch (paso()) {
                @case (0) {
                  <h2 class="sr-only" id="paso" tabindex="-1">Datos académicos</h2>
                  <div class="rejilla-2">
                    <app-campo para="carrera" etiqueta="Carrera que cursas" [error]="error('idCarrera')">
                      <select id="carrera" name="carrera" [(ngModel)]="d.idCarrera" (ngModelChange)="corregido('idCarrera')"><option [ngValue]="null">Elige una carrera</option>@for (x of condiciones.datos()!.carreras; track x.id) { <option [ngValue]="x.id">{{ x.nombre }}</option> }</select>
                    </app-campo>
                    <app-campo para="semestre" etiqueta="Semestre que cursas" [error]="error('semestre')"><input id="semestre" name="semestre" inputmode="numeric" autocomplete="off" [(ngModel)]="d.semestre" (ngModelChange)="corregido('semestre')" /></app-campo>
                    <app-campo para="malla" etiqueta="Porcentaje de malla aprobada" ayuda="De 0 a 100" [error]="error('porcentajeMalla')"><input id="malla" name="malla" inputmode="decimal" autocomplete="off" [(ngModel)]="d.porcentajeMalla" (ngModelChange)="corregido('porcentajeMalla')" /></app-campo>
                    <app-campo para="calificacion" etiqueta="Calificación en la asignatura" ayuda="Sobre 10" [error]="error('calificacion')"><input id="calificacion" name="calificacion" inputmode="decimal" autocomplete="off" [(ngModel)]="d.calificacion" (ngModelChange)="corregido('calificacion')" /></app-campo>
                    <app-campo para="horas" etiqueta="Horas semanales disponibles" [ayuda]="'La asignatura requiere ' + (o.horasSemanales | number) + ' h'" [error]="error('horasDisponibles')"><input id="horas" name="horas" inputmode="decimal" autocomplete="off" [(ngModel)]="d.horasDisponibles" (ngModelChange)="corregido('horasDisponibles')" /></app-campo>
                    @if (preguntaPractica()) {
                      <fieldset class="campo" [class.con-error]="error('practicaLaboral')" [attr.aria-describedby]="error('practicaLaboral') ? 'practica-err' : null">
                        <legend class="etiqueta">¿Aplicarás la ayudantía como práctica laboral?<span class="obligatorio" aria-hidden="true">*</span></legend>
                        <div class="fila opciones">
                          <label class="opcion"><input type="radio" name="practica" [value]="false" [(ngModel)]="d.practicaLaboral" (ngModelChange)="corregido('practicaLaboral')" [attr.aria-invalid]="!!error('practicaLaboral')" /> No</label>
                          <label class="opcion"><input type="radio" name="practica" [value]="true" [(ngModel)]="d.practicaLaboral" (ngModelChange)="corregido('practicaLaboral')" /> Sí</label>
                        </div>
                        @if (error('practicaLaboral'); as x) { <span class="error-campo" id="practica-err">{{ x }}</span> }
                      </fieldset>
                    }
                  </div>
                  <div class="acciones-pie">
                    <button type="button" class="btn btn-primario" (click)="continuarDatos()">Continuar</button>
                    <button type="button" class="btn btn-texto" (click)="cancelar()">Cancelar</button>
                  </div>
                }
                @case (1) {
                  <h2 class="sr-only" id="paso" tabindex="-1">Documentos</h2>
                  @if (error('documentos'); as x) { <p class="error-campo" role="alert">{{ x }}</p> }
                  @for (t of c.version.documentos; track t.id) {
                    @let campo = campoDocumento(t.id);
                    <app-adjunto [para]="'doc' + t.id" [etiqueta]="t.nombre" [formatos]="t.formatos" [maximoMb]="t.tamanoMaximoKb / 1024" [opcional]="!t.obligatorio" [archivo]="adjunto(t.id)" [error]="error(campo)"
                                 (elegido)="adjuntar(t.id, $event)" (quitado)="quitar(t.id)" />
                  }
                  <div class="acciones-pie">
                    <button type="button" class="btn btn-primario" (click)="continuarDocumentos()">Continuar</button>
                    <button type="button" class="btn btn-secundario" (click)="ir(0)">Volver</button>
                  </div>
                }
                @default {
                  <h2 class="sr-only" id="paso" tabindex="-1">Revisión</h2>
                  <div class="fila-entre"><h3>Datos académicos</h3><button type="button" class="btn btn-texto btn-pequeno" (click)="ir(0)" aria-label="Editar los datos académicos"><app-icono nombre="pencil" />Editar</button></div>
                  <dl class="datos">
                    <dt>Carrera</dt><dd>{{ nombreCarrera() }}</dd>
                    <dt>Semestre</dt><dd>{{ d.semestre }}</dd>
                    <dt>Malla aprobada</dt><dd>{{ num(d.porcentajeMalla) | number: '1.0-2' }} %</dd>
                    <dt>Calificación en la asignatura</dt><dd>{{ num(d.calificacion) | number: '1.0-2' }}</dd>
                    <dt>Horas disponibles</dt><dd>{{ num(d.horasDisponibles) | number: '1.0-1' }} h semanales</dd>
                    <dt>Práctica laboral</dt><dd>{{ practica() ? 'Sí' : 'No' }}</dd>
                  </dl>
                  <hr />
                  <div class="fila-entre"><h3>Documentos</h3><button type="button" class="btn btn-texto btn-pequeno" (click)="ir(1)" aria-label="Editar los documentos"><app-icono nombre="pencil" />Editar</button></div>
                  <dl class="datos">
                    @for (t of c.version.documentos; track t.id) { @if (adjunto(t.id); as a) { <dt>{{ t.nombre }}</dt><dd class="archivo">{{ a.nombre }} <span class="texto-sec">({{ tamano(a.tamano) }})</span></dd> } }
                  </dl>
                  <hr />
                  <h3>Requisitos que se verificarán</h3>
                  <ul class="literales">@for (r of requisitos(); track r.id) { <li><span>{{ r.literal }})</span><p>{{ r.descripcion }}</p></li> }</ul>
                  <div class="acciones-pie">
                    <button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="enviar()"><app-icono nombre="send" />{{ envio.enviando() ? 'Enviando…' : 'Enviar postulación' }}</button>
                    <button type="button" class="btn btn-secundario" [disabled]="envio.enviando()" (click)="ir(1)">Volver</button>
                  </div>
                }
              }
            </div>
          </form>
          <aside class="seccion pila-8" aria-labelledby="t-resumen">
            <h2 id="t-resumen">{{ o.asignatura }}</h2>
            <dl class="datos apilado">
              <dt>Convocatoria</dt><dd>{{ c.nombre }}</dd>
              <dt>Carrera</dt><dd>{{ c.carrera }}</dd>
              @if (o.docente) { <dt>Docente</dt><dd>{{ o.docente }}</dd> }
              <dt>Modalidad</dt><dd>{{ o.modalidad }}, {{ o.horasSemanales | number }} h semanales</dd>
              <dt>Cupos</dt><dd>{{ o.cupos }}</dd>
              <dt>Cierre de inscripción</dt><dd>{{ c.inscripcionHasta | date: 'dd/MM/yyyy' }}</dd>
            </dl>
          </aside>
        </div>
      }
    }
  `,
  styles: `
    .opciones { gap: 8px var(--e6); min-height: 40px; }
    hr { border: none; border-top: var(--borde); width: 100%; margin: 0; }
    .rejilla-2 { row-gap: var(--e5); }
    .archivo { overflow-wrap: anywhere; }
  `,
})
export class Postular {
  readonly id = input('', { transform: textoDeRuta });
  readonly idOferta = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiPostulaciones);
  private readonly convocatorias = inject(ApiConvocatorias);
  private readonly router = inject(Router);
  private readonly confirmacion = inject(Confirmacion);
  private readonly mensajes = inject(Mensajes);

  protected readonly convocatoria = new Consulta(() => this.convocatorias.obtener(this.id()));
  protected readonly condiciones = new Consulta(() => this.api.condiciones(this.id()));
  protected readonly envio = new Envio();
  protected readonly paso = signal(0);
  protected readonly archivos = signal(new Map<number, File>());
  protected d = { idCarrera: null as number | null, semestre: '', porcentajeMalla: '', calificacion: '', horasDisponibles: '', practicaLaboral: null as boolean | null };

  protected readonly oferta = computed(() => this.convocatoria.datos()?.ofertas.find((o) => String(o.id) === this.idOferta() && o.estado === 'ACTIVA'));
  protected readonly noDisponible = computed(() => this.convocatoria.estadoError() === 404 || (!!this.convocatoria.datos() && !this.oferta()));
  /** Si la modalidad ya es práctica laboral, no hay nada que preguntar. */
  protected readonly preguntaPractica = computed(() => !this.convocatoria.datos()?.version.modalidades.find((m) => m.id === this.oferta()?.idModalidad)?.practicaLaboral);
  protected readonly tamano = tamano;
  protected readonly campoDocumento = campoDocumento;

  constructor() {
    effect(() => { if (this.id()) untracked(() => { this.convocatoria.cargar(); this.condiciones.cargar(); }); });
    effect(() => { const carrera = this.condiciones.datos()?.idCarrera; if (carrera) this.d.idCarrera ??= carrera; });
    // Lo que rechaza el servidor puede ser de otro paso: se vuelve a él para que el mensaje se vea junto a su campo
    effect(() => {
      const campos = Object.keys(this.envio.campos());
      if (campos.length) this.paso.set(campos.some((c) => !c.startsWith('documentos')) ? 0 : 1);
    });
  }

  protected num(texto: string): number | null { return leerNumero(texto); }
  protected practica(): boolean { return !this.preguntaPractica() || !!this.d.practicaLaboral; }
  protected nombreCarrera(): string { return this.condiciones.datos()?.carreras.find((c) => c.id === this.d.idCarrera)?.nombre ?? ''; }
  protected requisitos() { return this.convocatoria.datos()!.version.requisitos.filter((r) => !r.soloPracticaLaboral || this.practica()); }

  protected error(campo: string): string { return this.envio.campos()[campo] ?? ''; }
  protected corregido(campo: string): void {
    if (this.error(campo)) this.envio.campos.update(({ [campo]: _, ...resto }) => resto);
  }

  protected ir(paso: number): void {
    this.envio.limpiar();
    this.paso.set(paso);
    // Quien usa el teclado o un lector de pantalla sigue desde el comienzo del paso
    setTimeout(() => document.getElementById('paso')?.focus());
  }

  protected continuarDatos(): void {
    const d = this.d;
    const semestre = leerNumero(d.semestre);
    const horas = leerNumero(d.horasDisponibles);
    const fuera = (texto: string, maximo: number) => { const n = leerNumero(texto); return n === null || n > maximo || decimales(texto) > 2; };
    const e: Record<string, string> = {};
    if (!d.idCarrera) e['idCarrera'] = 'Elige la carrera que cursas.';
    if (semestre === null || !Number.isInteger(semestre) || semestre < 1 || semestre > 12) e['semestre'] = 'Indica un semestre entre 1 y 12.';
    if (fuera(d.porcentajeMalla, 100)) e['porcentajeMalla'] = 'Indica un porcentaje entre 0 y 100, con hasta dos decimales.';
    if (fuera(d.calificacion, 10)) e['calificacion'] = 'Indica una calificación entre 0 y 10, con hasta dos decimales.';
    if (!horas || horas > 168 || decimales(d.horasDisponibles) > 1) e['horasDisponibles'] = 'Indica las horas semanales, con hasta un decimal.';
    if (this.preguntaPractica() && d.practicaLaboral === null) e['practicaLaboral'] = 'Elige una opción.';
    if (!this.envio.rechazar(e)) this.ir(1);
  }

  protected adjunto(id: number): { nombre: string; tamano: number } | null {
    const a = this.archivos().get(id);
    return a ? { nombre: a.name, tamano: a.size } : null;
  }
  protected adjuntar(id: number, archivo: File): void {
    this.archivos.update((m) => new Map(m).set(id, archivo));
    this.corregido(campoDocumento(id));
  }
  protected quitar(id: number): void {
    this.archivos.update((m) => { const n = new Map(m); n.delete(id); return n; });
  }
  protected continuarDocumentos(): void {
    const faltan = this.convocatoria.datos()!.version.documentos.filter((t) => t.obligatorio && !this.archivos().has(t.id));
    if (!this.envio.rechazar(Object.fromEntries(faltan.map((t) => [campoDocumento(t.id), 'Adjunta el archivo.'])))) this.ir(2);
  }

  protected async cancelar(): Promise<void> {
    const d = this.d;
    const escribio = this.archivos().size > 0 || !!(d.semestre || d.porcentajeMalla || d.calificacion || d.horasDisponibles);
    if (!escribio || await this.confirmacion.pedir({ titulo: 'Cancelar la postulación', mensaje: 'Se descartará lo que escribiste y los archivos que elegiste.', confirmar: 'Descartar' })) {
      void this.router.navigate(['/estudiante/convocatorias', this.id()]);
    }
  }

  protected async enviar(): Promise<void> {
    const ok = await this.confirmacion.pedir({
      titulo: 'Enviar postulación',
      mensaje: `Vas a postular a ${this.oferta()!.asignatura}. Después de enviarla no podrás cambiar los datos.`,
      confirmar: 'Enviar',
    });
    if (!ok) return;
    const { idCarrera, semestre, porcentajeMalla, calificacion, horasDisponibles } = this.d;
    const datos = {
      idOferta: Number(this.idOferta()), idCarrera, semestre: leerNumero(semestre), porcentajeMalla: leerNumero(porcentajeMalla),
      calificacion: leerNumero(calificacion), horasDisponibles: leerNumero(horasDisponibles), practicaLaboral: this.practica(),
    };
    void this.envio.hacer(this.api.enviar(datos, this.archivos()), (p) => {
      this.mensajes.exito('Postulación enviada.');
      void this.router.navigate(['/estudiante/postulaciones', p.id]);
    });
  }
}
