import { DatePipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Observable, of, switchMap, tap } from 'rxjs';
import { Consulta, Envio } from '../../api/consulta';
import { ApiConvocatorias } from '../../api/convocatorias';
import { leerProblema } from '../../api/problema';
import type { CierrePropuesto, Convocatoria, EdicionConvocatoria } from '../../api/tipos';
import { Adjunto } from '../../ui/adjunto';
import { Campo } from '../../ui/campo';
import { Confirmacion } from '../../ui/confirmacion';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';

/** Preparar y publicar una convocatoria (CU-13; RF-008 a RF-010, RF-057). */
@Component({
  selector: 'app-convocatoria-editor',
  imports: [FormsModule, RouterLink, DatePipe, Icono, Insignia, Campo, Adjunto, Espera, ErrorEnvio],
  template: `
    <nav class="migas" aria-label="Ubicación"><a routerLink="/coordinador/convocatorias">Convocatorias</a> / <span aria-current="page">{{ titulo() }}</span></nav>
    @if (id() && (consulta.estadoError() === 404 || (consulta.datos() && consulta.datos()!.etapa !== 'BORRADOR'))) {
      <div class="encabezado-vista"><div><h1>Borrador no disponible</h1></div></div>
      <div class="vacio"><p>El borrador no existe o ya se publicó.</p><a class="btn btn-secundario" routerLink="/coordinador/convocatorias">Ver convocatorias</a></div>
    } @else if (id() && !consulta.datos()) { <app-espera [consulta]="consulta" />
    } @else if (!opciones.datos()) { <app-espera [consulta]="opciones" />
    } @else {
      <div class="encabezado-vista">
        <div><div class="titulo-estado"><h1>{{ titulo() }}</h1>@if (guardada()) { <app-insignia clave="convocatoria.BORRADOR" /> }</div></div>
        @if (guardada()) { <button type="button" class="btn btn-texto peligro" (click)="descartar()"><app-icono nombre="trash-2" />Descartar borrador</button> }
      </div>
      <form class="pila contenido-max" (submit)="$event.preventDefault()" novalidate>
        @if (!version()) { <div class="franja tono-error" role="alert"><app-icono nombre="circle-x" /><p>No hay un reglamento vigente. Solicita al gestor normativo que active uno.</p></div> }
        <app-error-envio [error]="envio.error()" />

        <section class="seccion bloque" aria-labelledby="t-datos">
          <h2 id="t-datos">Datos generales</h2>
          <div class="pila">
            <div class="rejilla-2">
              <app-campo para="tipo" etiqueta="Tipo" [error]="error('tipo')">
                <select id="tipo" name="tipo" [(ngModel)]="d.tipo" (ngModelChange)="corregido('tipo')"><option [ngValue]="null">Elige el tipo</option><option value="ORDINARIA">Ordinaria</option><option value="EXTRAORDINARIA">Extraordinaria</option></select>
              </app-campo>
              <app-campo para="periodo" etiqueta="Período" [error]="error('idPeriodo')">
                <select id="periodo" name="periodo" [(ngModel)]="d.idPeriodo" (ngModelChange)="corregido('idPeriodo')"><option [ngValue]="null">Elige el período</option>@for (p of opciones.datos()!.periodos; track p.id) { <option [ngValue]="p.id">{{ p.nombre }}</option> }</select>
              </app-campo>
            </div>
            @if (version(); as v) {
              <details>
                <summary>{{ v.nombre }}</summary>
                <div class="rejilla-2 detalle-version">
                  <div><h3>Requisitos</h3><ul class="literales">@for (r of v.requisitos; track r.id) { <li><span>{{ r.literal }})</span><p>{{ r.descripcion }}</p></li> }</ul></div>
                  <div><h3>Documentos</h3><ul class="vinetas">@for (x of v.documentos; track x.id) { <li>{{ x.nombre }}{{ x.obligatorio ? '' : ' (opcional)' }}</li> }</ul></div>
                </div>
              </details>
            }
          </div>
        </section>

        <section class="seccion bloque" aria-labelledby="t-oferta">
          <h2 id="t-oferta">Asignaturas</h2>
          <div class="pila">
            @for (o of d.ofertas; track o; let i = $index) {
              @let campo = 'ofertas[' + i + '].';
              <fieldset class="renglon oferta">
                <legend class="sr-only">Asignatura {{ i + 1 }}</legend>
                <app-campo class="principal" [para]="'asig' + i" etiqueta="Asignatura" [error]="error(campo + 'idAsignatura')" [ayuda]="docente(o.idAsignatura)">
                  <select [id]="'asig' + i" [name]="'asig' + i" [(ngModel)]="o.idAsignatura" (ngModelChange)="corregido(campo + 'idAsignatura')"><option [ngValue]="null">Elige la asignatura</option>@for (a of asignaturas(); track a.id) { <option [ngValue]="a.id">{{ a.codigo }} · {{ a.nombre }}</option> }</select>
                </app-campo>
                <app-campo [para]="'mod' + i" etiqueta="Modalidad" [error]="error(campo + 'idModalidad')">
                  <select [id]="'mod' + i" [name]="'mod' + i" [(ngModel)]="o.idModalidad" (ngModelChange)="corregido(campo + 'idModalidad'); corregido(campo + 'horasSemanales')">@for (m of version()?.modalidades ?? []; track m.id) { <option [ngValue]="m.id">{{ m.nombre }}</option> }</select>
                </app-campo>
                <app-campo [para]="'hor' + i" etiqueta="Horas/semana" [error]="error(campo + 'horasSemanales')"><input [id]="'hor' + i" [name]="'hor' + i" type="number" min="0" step="0.5" [(ngModel)]="o.horasSemanales" (ngModelChange)="corregido(campo + 'horasSemanales')" /></app-campo>
                <app-campo [para]="'cup' + i" etiqueta="Cupos" [error]="error(campo + 'cupos')"><input [id]="'cup' + i" [name]="'cup' + i" type="number" min="1" [(ngModel)]="o.cupos" (ngModelChange)="corregido(campo + 'cupos')" /></app-campo>
                <button type="button" class="btn btn-texto quitar" (click)="quitar('ofertas', i)" [attr.aria-label]="'Quitar la asignatura ' + (i + 1)"><app-icono nombre="trash-2" /></button>
              </fieldset>
            }
            @if (error('ofertas'); as x) { <p class="error-campo" role="alert">{{ x }}</p> }
            <div><button type="button" class="btn btn-secundario btn-pequeno" [disabled]="!version()" (click)="agregarOferta()"><app-icono nombre="plus" />Agregar asignatura</button></div>
          </div>
        </section>

        <section class="seccion bloque" aria-labelledby="t-fechas">
          <h2 id="t-fechas">Fechas</h2>
          <div class="pila">
            <div class="rejilla-3">
              <app-campo para="inicio" etiqueta="Inicio de inscripción" [error]="error('inscripcionDesde')"><input id="inicio" name="inicio" type="date" [ngModel]="d.inscripcionDesde" (ngModelChange)="cambiarInicio($event)" /></app-campo>
              <app-campo para="fin" etiqueta="Fin de inscripción" [error]="error('inscripcionHasta')" [ayuda]="version() ? version()!.diasInscripcion + ' días laborables' : ''"><input id="fin" name="fin" type="date" [ngModel]="d.inscripcionHasta" (ngModelChange)="d.inscripcionHasta = $event || null; cierre.set(undefined); corregido('inscripcionHasta')" /></app-campo>
              <app-campo para="oposicion" etiqueta="Oposición prevista" [error]="error('oposicionPrevista')"><input id="oposicion" name="oposicion" type="date" [ngModel]="d.oposicionPrevista" (ngModelChange)="d.oposicionPrevista = $event || null; corregido('oposicionPrevista')" /></app-campo>
            </div>
            @if (cierre()?.noLaborables?.length) {
              <p class="texto-sec pequeno" role="status">El plazo no cuenta: @for (n of cierre()!.noLaborables; track n.desde; let ultimo = $last) { {{ n.descripcion }} ({{ n.desde | date: 'dd/MM/yyyy' }}@if (n.hasta !== n.desde) { al {{ n.hasta | date: 'dd/MM/yyyy' }}}){{ ultimo ? '.' : ',' }} }</p>
            }
            @if (d.calendario.length) { <h3>Otras actividades</h3> }
            @for (a of d.calendario; track a; let i = $index) {
              @let campo = 'calendario[' + i + '].';
              <fieldset class="renglon actividad">
                <legend class="sr-only">Actividad {{ i + 1 }}</legend>
                <app-campo class="principal" [para]="'act' + i" etiqueta="Actividad" [error]="error(campo + 'nombre')"><input [id]="'act' + i" [name]="'act' + i" [(ngModel)]="a.nombre" (ngModelChange)="corregido(campo + 'nombre')" /></app-campo>
                <app-campo [para]="'fec' + i" etiqueta="Fecha" [error]="error(campo + 'fecha')"><input [id]="'fec' + i" [name]="'fec' + i" type="date" [ngModel]="a.fecha" (ngModelChange)="a.fecha = $event || null; corregido(campo + 'fecha')" /></app-campo>
                <button type="button" class="btn btn-texto quitar" (click)="quitar('calendario', i)" [attr.aria-label]="'Quitar la actividad ' + (i + 1)"><app-icono nombre="trash-2" /></button>
              </fieldset>
            }
            <div><button type="button" class="btn btn-secundario btn-pequeno" (click)="d.calendario.push({ nombre: '', fecha: null })"><app-icono nombre="plus" />Agregar actividad</button></div>
          </div>
        </section>

        <section class="seccion bloque" aria-labelledby="t-docs">
          <h2 id="t-docs">Documentos</h2>
          <app-adjunto para="bases" etiqueta="Bases del concurso" [formatos]="['PDF']" [maximoMb]="5" [archivo]="bases()" [error]="error('bases')" (elegido)="archivo.set($event); corregido('bases')" />
        </section>

        <div class="barra-acciones">
          <button type="button" class="btn btn-primario" [disabled]="!version() || envio.enviando()" (click)="publicar()">Publicar convocatoria</button>
          <button type="button" class="btn btn-secundario" [disabled]="!version() || envio.enviando()" (click)="guardar()">Guardar borrador</button>
        </div>
      </form>
    }
  `,
  styles: `
    .bloque { display: grid; grid-template-columns: 180px minmax(0, 1fr); gap: var(--e4) var(--e8); }
    details { border-top: var(--borde); padding-top: 14px; font-size: var(--t-dato); }
    summary { cursor: pointer; color: var(--verde-700); font-weight: 600; }
    .detalle-version { margin-top: 14px; }
    .detalle-version h3 { margin-bottom: 8px; }
    .renglon { display: grid; gap: 6px 14px; align-items: start; padding-bottom: var(--e4); border-bottom: 1px solid var(--neutro-100); }
    .oferta { grid-template-columns: minmax(200px, 1fr) 160px 116px 84px 40px; }
    .actividad { grid-template-columns: minmax(200px, 1fr) 180px 40px; }
    .quitar { padding-inline: 0; margin-top: 26px; }
    .barra-acciones { position: sticky; bottom: 0; z-index: 5; display: flex; flex-wrap: wrap; gap: 10px; padding: 14px var(--hoja); background: var(--neutro-0); border: var(--borde); border-radius: var(--radio-hoja); }
    @media (max-width: 1180px) { .bloque { grid-template-columns: minmax(0, 1fr); } }
    @media (max-width: 767px) {
      .oferta, .actividad { grid-template-columns: 1fr 1fr; }
      .principal { grid-column: 1 / -1; }
      .quitar { justify-self: start; padding-inline: 12px; }
      .barra-acciones { position: static; } .barra-acciones .btn { flex: 1 1 100%; }
    }
  `,
})
export class ConvocatoriaEditor {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiConvocatorias);
  private readonly router = inject(Router);
  private readonly confirmacion = inject(Confirmacion);
  private readonly mensajes = inject(Mensajes);

  protected readonly opciones = new Consulta(() => this.api.opciones());
  protected readonly consulta = new Consulta(() => this.api.obtener(this.id()));
  protected readonly envio = new Envio();
  /** Lo último que guardó el servidor. Existe antes de que cambie la dirección si falló la subida de las bases. */
  protected readonly guardada = signal<Convocatoria | undefined>(undefined);
  protected readonly archivo = signal<File | undefined>(undefined);
  protected readonly cierre = signal<CierrePropuesto | undefined>(undefined);
  protected d: EdicionConvocatoria = { tipo: null, idPeriodo: null, inscripcionDesde: null, inscripcionHasta: null, oposicionPrevista: null, ofertas: [], calendario: [], revision: 0 };

  protected readonly version = computed(() => this.opciones.datos()?.version ?? null);
  protected readonly titulo = computed(() => this.guardada()?.nombre ?? (this.id() ? 'Convocatoria' : 'Nueva convocatoria'));
  protected readonly bases = computed(() => {
    const a = this.archivo();
    return a ? { nombre: a.name, tamano: a.size } : this.guardada()?.bases ?? null;
  });
  protected readonly asignaturas = computed(() => this.opciones.datos()?.asignaturas ?? []);

  constructor() {
    this.opciones.cargar();
    effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); });
    effect(() => {
      const c = this.consulta.datos();
      if (c) untracked(() => this.abrir(c));
    });
    effect(() => {
      const vigente = this.opciones.datos()?.periodos.find((p) => p.vigente);
      if (vigente && !untracked(this.id)) this.d.idPeriodo ??= vigente.id;
    });
  }

  private abrir(c: Convocatoria): void {
    this.guardada.set(c);
    this.d = {
      tipo: c.tipo, idPeriodo: c.idPeriodo, inscripcionDesde: c.inscripcionDesde, inscripcionHasta: c.inscripcionHasta, oposicionPrevista: c.oposicionPrevista, revision: c.revision,
      ofertas: c.ofertas.map(({ idAsignatura, idModalidad, horasSemanales, cupos }) => ({ idAsignatura, idModalidad, horasSemanales, cupos })),
      calendario: c.calendario.map((a) => ({ ...a })),
    };
  }

  protected error(campo: string): string { return this.envio.campos()[campo] ?? ''; }
  /** El mensaje de un campo desaparece cuando se cambia su valor. */
  protected corregido(campo: string): void {
    if (this.error(campo)) this.envio.campos.update(({ [campo]: _, ...resto }) => resto);
  }

  protected docente(idAsignatura: number | null): string {
    if (!idAsignatura || !this.d.idPeriodo) return '';
    const responsable = this.asignaturas().find((a) => a.id === idAsignatura)?.responsables.find((r) => r.idPeriodo === this.d.idPeriodo);
    return responsable ? `Docente responsable: ${responsable.docente}` : 'Sin docente responsable en este período.';
  }

  protected agregarOferta(): void {
    const modalidad = this.version()?.modalidades[0];
    this.d.ofertas.push({ idAsignatura: null, idModalidad: modalidad?.id ?? null, horasSemanales: modalidad?.horasMin ?? null, cupos: 1 });
    this.corregido('ofertas');
  }
  /** Los mensajes llevan la posición del renglón: al quitar uno dejarían de corresponder. */
  protected quitar(lista: 'ofertas' | 'calendario', i: number): void {
    this.d[lista].splice(i, 1);
    this.envio.campos.update((c) => Object.fromEntries(Object.entries(c).filter(([campo]) => !campo.startsWith(`${lista}[`))));
  }

  protected cambiarInicio(desde: string): void {
    this.d.inscripcionDesde = desde || null;
    this.corregido('inscripcionDesde');
    this.cierre.set(undefined);
    if (!desde) return;
    this.api.cierrePropuesto(desde).subscribe({
      next: (c) => {
        if (this.d.inscripcionDesde !== desde) return;
        this.d.inscripcionHasta = c.hasta;
        this.cierre.set(c);
        this.corregido('inscripcionHasta');
      },
      // La propuesta es una ayuda: si no llega, la fecha se escribe a mano
      error: () => undefined,
    });
  }

  private guardarTodo(): Observable<Convocatoria> {
    const recordar = tap((c: Convocatoria) => { this.guardada.set(c); this.d.revision = c.revision; });
    return this.api.guardar(this.d, this.guardada()?.id).pipe(recordar, switchMap((c) => {
      const archivo = this.archivo();
      return archivo ? this.api.subirBases(c.id, archivo).pipe(recordar, tap(() => this.archivo.set(undefined))) : of(c);
    }));
  }

  protected guardar(): void {
    void this.envio.hacer(this.guardarTodo(), (c) => {
      this.mensajes.exito('Borrador guardado.');
      if (!this.id()) void this.router.navigate(['/coordinador/convocatorias', c.id, 'editar'], { replaceUrl: true });
    });
  }

  protected publicar(): void {
    void this.envio.hacer(this.api.comprobar(this.d, !!this.bases()), async () => {
      const ok = await this.confirmacion.pedir({
        titulo: 'Publicar convocatoria',
        mensaje: 'Los estudiantes podrán verla. Ya no se podrá editar ni descartar.',
        confirmar: 'Publicar',
      });
      if (!ok) return;
      void this.envio.hacer(this.guardarTodo().pipe(switchMap((c) => this.api.publicar(c.id, this.d))), (c) => {
        this.mensajes.exito('Convocatoria publicada.');
        void this.router.navigate(['/coordinador/convocatorias', c.id]);
      });
    });
  }

  protected async descartar(): Promise<void> {
    const ok = await this.confirmacion.pedir({ titulo: 'Descartar borrador', mensaje: 'Se eliminará el borrador.', irreversible: true, confirmar: 'Descartar', peligro: true });
    if (!ok) return;
    this.api.descartar(this.guardada()!.id).subscribe({
      next: () => { this.mensajes.exito('Borrador descartado.'); void this.router.navigate(['/coordinador/convocatorias']); },
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
