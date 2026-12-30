import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, linkedSignal, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Envio } from '../../api/consulta';
import { ApiRevision } from '../../api/revision';
import type { CambioDeResultado, CorreccionDeAdmision, RequisitoVerificado, ResultadoDeRequisito, RevisionDePostulacion } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { CamposResolucion, faltaEnResolucion, resolucionNueva } from '../../ui/campos-resolucion';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';

interface Verificacion { resultado: ResultadoDeRequisito | null; observacion: string; idDocumento: number | null; }
const OPCIONES: { valor: ResultadoDeRequisito | null; texto: string }[] = [{ valor: null, texto: 'Sin verificar' }, { valor: 'CUMPLE', texto: 'Cumple' }, { valor: 'NO_CUMPLE', texto: 'No cumple' }];

/** Verificación de los requisitos del reglamento, decisión de admitir o no y su corrección posterior (CU-22, CU-30; RF-016, RF-061). Solo para el coordinador. */
@Component({
  selector: 'app-admision',
  imports: [FormsModule, DatePipe, Campo, CamposResolucion, Dialogo, ErrorEnvio, Icono, Insignia],
  template: `
    <section class="hoja" aria-labelledby="t-req">
      <div class="hoja-cab"><h2 id="t-req">Requisitos</h2>@if (postulacion().correccion && !corrigiendo()) { <button type="button" class="btn btn-secundario btn-pequeno" (click)="corrigiendo.set(true)">{{ postulacion().correccion!.admision ? 'Corregir la admisión' : 'Corregir la verificación' }}</button> }</div>
      <ul class="lista">
        @for (r of postulacion().requisitos; track r.id) {
          @let v = verificaciones()[r.id];
          <li>
            <div class="crece literal"><strong>{{ r.literal }})</strong>
              <div><p>{{ r.descripcion }}</p>@if (r.documentos.length) { <p class="texto-sec pequeno">{{ r.documentos.join(', ') }}</p> }
                @if (r.verificador) { <p class="texto-sec pequeno">{{ r.verificador }}, {{ r.verificadoEn | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}</p> }</div></div>
            @if (!r.aplica) { <app-insignia clave="requisito.NO_APLICA" /> }
            @else if (!verificable()) { <app-insignia [clave]="'requisito.' + (r.resultado ?? 'SIN_VERIFICAR')" /> }
            @else {
              <fieldset class="opciones">
                <legend class="sr-only">Requisito {{ r.literal }})</legend>
                @for (o of opciones; track o.texto) {
                  @let falta = r.esAval && o.valor === 'CUMPLE' && !postulacion().aval?.favorable;
                  @if (o.valor || editable() || !r.resultado) {
                    <label class="opcion" [class.elegida]="v.resultado === o.valor" [class.bloqueada]="falta" [attr.title]="falta ? 'Necesita el aval favorable del docente' : null">
                      <input type="radio" [name]="'req-' + r.id" [checked]="v.resultado === o.valor" [disabled]="falta" (change)="anotar(r.id, { resultado: o.valor })" />{{ o.texto }}</label>
                  }
                }
              </fieldset>
            }
            @if (r.aplica && verificable() && v.resultado) {
              <div class="detalle">
                <app-campo [para]="'obs-r' + r.id" etiqueta="Observación (opcional)" [opcional]="true"><input [id]="'obs-r' + r.id" maxlength="500" [ngModel]="v.observacion" (ngModelChange)="anotar(r.id, { observacion: $event })" /></app-campo>
                <app-campo [para]="'doc-r' + r.id" etiqueta="Respaldo (opcional)" [opcional]="true">
                  <select [id]="'doc-r' + r.id" [ngModel]="v.idDocumento" (ngModelChange)="anotar(r.id, { idDocumento: $event })"><option [ngValue]="null">Ninguno</option>@for (d of postulacion().documentos; track d.id) { <option [ngValue]="d.id">{{ d.tipo }}</option> }</select></app-campo>
              </div>
            } @else if (!verificable() && r.observacion) { <p class="observacion">{{ r.observacion }}</p> }
            @if (envio.campos()['requisitos[' + r.id + ']']; as e) { <p class="error-campo" role="alert">{{ e }}</p> }
          </li>
        }
      </ul>
      @if (editable()) {
        <div class="pie pila-8">
          <app-error-envio [error]="envio.error()" />
          <button type="button" class="btn btn-secundario" [disabled]="!cambios().length || envio.enviando()" (click)="guardar()">Guardar verificación</button>
        </div>
      }
    </section>
    @if (corrigiendo() && postulacion().correccion; as posible) {
      <form class="seccion pila" aria-labelledby="t-corr" (ngSubmit)="revisar()">
        <h2 id="t-corr">Corrección</h2>
        <app-error-envio [error]="envio.error()" />
        @if (posible.admision) {
          <fieldset class="opciones">
            <legend class="sr-only">Admisión</legend>
            @for (o of [true, false]; track o) {
              <label class="opcion" [class.elegida]="queda() === o"><input type="radio" name="queda" [checked]="queda() === o" (change)="queda.set(o)" />{{ o ? 'Admitida' : 'No admitida' }}</label>
            }
          </fieldset>
        }
        <app-campo para="motivo-corr" etiqueta="Motivo" [ayuda]="cambiaAdmision() && !queda() ? 'Lo verá el estudiante.' : ''" [error]="envio.campos()['motivo']"><textarea id="motivo-corr" name="motivo" maxlength="500" [ngModel]="motivo()" (ngModelChange)="motivo.set($event)"></textarea></app-campo>
        @if (posible.resultadosPublicados) {
          <p class="texto-sec pequeno">Los resultados ya se publicaron. Escribe la resolución que autoriza el cambio.</p>
          <app-campos-resolucion [resolucion]="resolucion" [errores]="envio.campos()" />
        }
        <div class="fila"><button type="submit" class="btn btn-primario" [disabled]="(!cambios().length && !cambiaAdmision()) || envio.enviando()">Corregir</button><button type="button" class="btn btn-secundario" (click)="cancelar()">Cancelar</button></div>
      </form>
      <app-dialogo titulo="Corregir la admisión" [abierto]="!!efectos()" (cerrar)="efectos.set(null)">
        <app-error-envio [error]="decision.error()" />
        <p>{{ postulacion().estudiante }} {{ queda() ? 'volverá al concurso' : 'saldrá del concurso' }} de {{ postulacion().asignatura }} y recibirá un aviso.</p>
        @if (efectos()?.length) {
          <p>También cambia el orden de mérito y se generará un acta nueva.</p>
          <ul class="lista efectos">@for (x of efectos(); track x.idPostulacion) { <li><div class="crece"><p class="fuerte">{{ x.estudiante }}</p><p>Antes: {{ x.antes }}</p><p>Ahora: {{ x.ahora ?? 'Fuera del concurso' }}</p></div></li> }</ul>
        }
        <ng-container pie>
          <button type="button" class="btn btn-secundario" (click)="efectos.set(null)">Cancelar</button>
          <button type="button" class="btn" [class.btn-primario]="queda()" [class.btn-peligro]="!queda()" [disabled]="decision.enviando()" (click)="corregir()">Corregir</button>
        </ng-container>
      </app-dialogo>
    }
    @if (editable()) {
      <section class="seccion pila" aria-labelledby="t-adm">
        <h2 id="t-adm">Admisión</h2>
        <app-error-envio [error]="decision.error()" />
        @if (postulacion().faltaParaAdmitir.length) {
          <div id="falta"><p>Para admitir falta:</p>
            <ul class="falta">@for (f of postulacion().faltaParaAdmitir; track f) { <li><app-icono nombre="circle" [tamano]="12" />{{ f }}</li> }</ul></div>
        }
        <div class="fila">
          <button type="button" class="btn btn-primario" [disabled]="!puedeAdmitir() || decision.enviando()" [attr.aria-describedby]="postulacion().faltaParaAdmitir.length ? 'falta' : null" (click)="abrir('admitir')">Admitir</button>
          <button type="button" class="btn btn-secundario peligro" [disabled]="decision.enviando()" (click)="abrir('no-admitir')">No admitir</button>
        </div>
        @if (cambios().length) { <p class="texto-sec pequeno">Guarda la verificación antes de admitir.</p> }
      </section>
    }
    <app-dialogo [titulo]="dialogo() === 'admitir' ? 'Admitir la postulación' : 'No admitir la postulación'" [abierto]="!!dialogo()" (cerrar)="dialogo.set(null)">
      <app-error-envio [error]="decision.error()" />
      @if (dialogo() === 'admitir') { <p>{{ postulacion().estudiante }} pasará a la etapa de selección de {{ postulacion().asignatura }} y recibirá un aviso.</p> }
      @if (dialogo() === 'no-admitir') {
        <p>{{ postulacion().estudiante }} no continuará en el concurso y recibirá un aviso con el enlace a este motivo.</p>
        <app-campo para="motivo" etiqueta="Motivo" [error]="decision.campos()['motivo']"><textarea id="motivo" maxlength="500" [ngModel]="motivo()" (ngModelChange)="motivo.set($event)"></textarea></app-campo>
      }
      <p class="fuerte">Después solo se podrá corregir, con un motivo que queda registrado.</p>
      <ng-container pie>
        <button type="button" class="btn btn-secundario" (click)="dialogo.set(null)">Cancelar</button>
        <button type="button" class="btn" [class.btn-primario]="dialogo() === 'admitir'" [class.btn-peligro]="dialogo() !== 'admitir'" [disabled]="decision.enviando()" (click)="decidir()">{{ dialogo() === 'admitir' ? 'Admitir' : 'No admitir' }}</button>
      </ng-container>
    </app-dialogo>
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: var(--e5); }
    .lista > li { flex-wrap: wrap; }
    .literal { flex: 1 1 280px; display: grid; grid-template-columns: 24px minmax(0, 1fr); font-size: var(--t-dato); }
    .literal strong { color: var(--verde-800); }
    .opciones { display: inline-flex; border: 1px solid var(--neutro-300); border-radius: var(--radio); overflow: hidden; margin: 0; padding: 0; }
    .opciones .opcion { gap: 7px; padding: 5px 12px; min-height: 34px; font-size: var(--t-nota); }
    .opciones .opcion + .opcion { border-left: 1px solid var(--neutro-300); }
    .elegida { background: var(--verde-50); color: var(--verde-800); font-weight: 600; }
    .bloqueada { color: var(--neutro-600); background: var(--neutro-100); cursor: not-allowed; }
    .opciones .opcion:has(input:focus-visible) { box-shadow: inset 0 0 0 2px var(--verde-600); }
    .detalle { flex: 1 1 100%; display: grid; grid-template-columns: minmax(0, 1fr) 230px; gap: var(--e3) var(--e4); padding-left: 24px; }
    .observacion, .error-campo { flex: 1 1 100%; padding-left: 24px; font-size: var(--t-dato); }
    .pie { padding: 14px var(--hoja); border-top: var(--borde); align-items: flex-start; }
    .efectos { border-block: var(--borde); }
    form .opciones { align-self: flex-start; }
    .falta { list-style: none; margin: 6px 0 0; padding: 0; font-size: var(--t-dato); }
    .falta li { display: flex; align-items: center; gap: 8px; padding: 3px 0; }
    .falta app-icono { color: var(--neutro-500); }
    @media (max-width: 767px) {
      .opciones { width: 100%; } .opciones .opcion { flex: 1; justify-content: center; min-height: 44px; padding-inline: 4px; }
      .detalle { grid-template-columns: 1fr; padding-left: 0; }
    }
  `,
})
export class Admision {
  readonly postulacion = input.required<RevisionDePostulacion>();
  readonly editable = input(false);
  readonly guardada = output<RevisionDePostulacion>();
  private readonly api = inject(ApiRevision);
  private readonly mensajes = inject(Mensajes);
  protected readonly opciones = OPCIONES;
  protected readonly envio = new Envio();
  protected readonly decision = new Envio();
  protected readonly dialogo = signal<'admitir' | 'no-admitir' | null>(null);
  protected readonly motivo = signal('');
  /** Con la admisión ya decidida, los cambios quedan como una corrección (CU-30; RF-061). */
  protected readonly corrigiendo = signal(false);
  protected readonly verificable = computed(() => this.editable() || this.corrigiendo());
  private readonly estaba = computed(() => this.postulacion().estado !== 'NO_ADMITIDA');
  protected readonly queda = linkedSignal(() => this.estaba());
  protected readonly cambiaAdmision = computed(() => this.queda() !== this.estaba());
  /** A quiénes les cambia el resultado; el coordinador los revisa antes de corregir. */
  protected readonly efectos = signal<CambioDeResultado[] | null>(null);
  protected resolucion = resolucionNueva();
  protected readonly verificaciones = linkedSignal<Record<number, Verificacion>>(() => this.registradas());
  protected readonly cambios = computed<RequisitoVerificado[]>(() => this.postulacion().requisitos.flatMap((r) => {
    const v = this.verificaciones()[r.id];
    const igual = v.resultado === r.resultado && (!v.resultado || (v.observacion.trim() === (r.observacion ?? '') && v.idDocumento === r.idDocumento));
    return igual ? [] : [{ id: r.id, resultado: v.resultado, observacion: v.observacion, idDocumento: v.idDocumento }];
  }));
  protected readonly puedeAdmitir = computed(() => !this.postulacion().faltaParaAdmitir.length && !this.cambios().length);

  protected anotar(id: number, cambio: Partial<Verificacion>): void {
    this.verificaciones.update((v) => ({ ...v, [id]: { ...v[id], ...cambio } }));
  }

  protected guardar(): void {
    void this.envio.hacer(this.api.verificarRequisitos(this.postulacion().id, this.cambios()), (p) => {
      this.guardada.emit(p);
      this.mensajes.exito('Verificación guardada.');
    });
  }

  protected revisar(): void {
    const faltan = {
      ...(!this.motivo().trim() && { motivo: 'Escribe el motivo de la corrección.' }),
      ...(this.postulacion().correccion!.resultadosPublicados && faltaEnResolucion(this.resolucion)),
    };
    if (this.envio.rechazar(faltan)) return;
    this.decision.limpiar();
    if (!this.cambiaAdmision()) { this.enviarCorreccion(this.envio); return; }
    void this.envio.hacer(this.api.previaDeCorreccion(this.postulacion().id, this.pedido()), (x) => this.efectos.set(x));
  }

  protected async corregir(): Promise<void> {
    await this.enviarCorreccion(this.decision);
    // Lo que se corrige en el formulario se señala allí
    const campos = this.decision.campos();
    if (Object.keys(campos).length) { this.efectos.set(null); this.envio.rechazar(campos); }
  }

  protected cancelar(): void {
    this.efectos.set(null);
    this.corrigiendo.set(false);
    this.envio.limpiar();
    this.motivo.set('');
    this.queda.set(this.estaba());
    this.resolucion = resolucionNueva();
    this.verificaciones.set(this.registradas());
  }

  private enviarCorreccion(envio: Envio): Promise<unknown> {
    return envio.hacer(this.api.corregir(this.postulacion().id, this.pedido()), (p) => {
      this.guardada.emit(p);
      this.cancelar();
      this.mensajes.exito('Corrección registrada.');
    });
  }

  private pedido(): CorreccionDeAdmision {
    const { admision, resultadosPublicados } = this.postulacion().correccion!;
    return { requisitos: this.cambios(), admitida: admision ? this.queda() : null, motivo: this.motivo(), resolucion: resultadosPublicados ? this.resolucion : null };
  }

  private registradas(): Record<number, Verificacion> {
    return Object.fromEntries(this.postulacion().requisitos.map((r) => [r.id, { resultado: r.resultado, observacion: r.observacion ?? '', idDocumento: r.idDocumento }]));
  }

  protected abrir(cual: 'admitir' | 'no-admitir'): void {
    this.decision.limpiar();
    this.motivo.set('');
    this.dialogo.set(cual);
  }

  protected decidir(): void {
    const admitida = this.dialogo() === 'admitir';
    if (!admitida && !this.motivo().trim()) { this.decision.rechazar({ motivo: 'Escribe el motivo.' }); return; }
    void this.decision.hacer(this.api.decidirAdmision(this.postulacion().id, admitida, admitida ? null : this.motivo()), (p) => {
      this.dialogo.set(null);
      this.guardada.emit(p);
      this.mensajes.exito(admitida ? 'Postulación admitida.' : 'Postulación no admitida.');
    });
  }
}
