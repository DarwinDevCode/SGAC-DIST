import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { Catalogos, TipoEstructura } from '../../api/catalogos';
import { Consulta, Envio } from '../../api/consulta';
import { leerProblema } from '../../api/problema';
import { Campo } from '../../ui/campo';
import { Confirmacion } from '../../ui/confirmacion';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Mensajes } from '../../ui/mensajes';

interface Fila { id: number; codigo: string; nombre: string; detalle: string; activo: boolean; idPadre: number | null; nivel: number | null; }
const TEXTOS: Record<TipoEstructura, { pestana: string; singular: string; desactivar: string }> = {
  unidades: { pestana: 'Unidades', singular: 'unidad', desactivar: 'No aparecerá al registrar carreras nuevas.' },
  carreras: { pestana: 'Carreras', singular: 'carrera', desactivar: 'No aparecerá en convocatorias nuevas.' },
  asignaturas: { pestana: 'Asignaturas', singular: 'asignatura', desactivar: 'No aparecerá en convocatorias nuevas.' },
};
const TIPOS = Object.keys(TEXTOS) as TipoEstructura[];

/** Unidades, carreras y asignaturas (CU-08; RF-006, RF-007). */
@Component({
  selector: 'app-estructura',
  imports: [FormsModule, Icono, Dialogo, Campo, Espera, ErrorEnvio],
  template: `
    <div class="encabezado-vista">
      <div><h1>Estructura académica</h1></div>
      <button type="button" class="btn btn-primario" (click)="abrir()"><app-icono nombre="plus" />Agregar {{ texto().singular }}</button>
    </div>
    <div class="hoja">
      <div class="pestanas" role="tablist" aria-label="Estructura académica">
        @for (t of tipos; track t) {
          <button type="button" role="tab" [id]="'tab-' + t" [attr.aria-selected]="tipo() === t" aria-controls="panel" [attr.tabindex]="tipo() === t ? 0 : -1" (click)="tipo.set(t)" (keydown)="tecla($event)">{{ textos[t].pestana }}</button>
        }
      </div>
      <section role="tabpanel" id="panel" [attr.aria-labelledby]="'tab-' + tipo()">
        @if (datos.datos()) {
          @if (filas().length) {
            <div class="tabla-contenedor"><table class="tabla tabla-tarjetas"><caption class="sr-only">{{ texto().pestana }}</caption>
              <thead><tr>@if (tipo() !== 'unidades') { <th scope="col">Código</th> }<th scope="col">Nombre</th>@if (tipo() !== 'unidades') { <th scope="col">{{ tipo() === 'carreras' ? 'Unidad' : 'Carrera y semestre' }}</th> }<th scope="col">Estado</th><th scope="col" class="acciones"><span class="sr-only">Acciones</span></th></tr></thead>
              <tbody>
                @for (x of filas(); track x.id) {
                  <tr>
                    @if (tipo() !== 'unidades') { <td data-etiqueta="Código">{{ x.codigo }}</td> }
                    <td><strong>{{ x.nombre }}</strong></td>
                    @if (tipo() !== 'unidades') { <td data-etiqueta="Pertenece a">{{ x.detalle }}</td> }
                    <td data-etiqueta="Estado"><span [class.texto-sec]="!x.activo">{{ x.activo ? 'Activa' : 'Desactivada' }}</span></td>
                    <td class="acciones">
                      <button type="button" class="btn btn-texto btn-pequeno" (click)="abrir(x)" [attr.aria-label]="'Editar ' + x.nombre">Editar</button>
                      <button type="button" class="btn btn-texto btn-pequeno" (click)="estado(x)" [attr.aria-label]="(x.activo ? 'Desactivar ' : 'Reactivar ') + x.nombre">{{ x.activo ? 'Desactivar' : 'Reactivar' }}</button>
                    </td>
                  </tr>
                }
              </tbody>
            </table></div>
          } @else { <div class="vacio"><p>Todavía no hay {{ texto().pestana.toLowerCase() }}.</p></div> }
        } @else { <app-espera [consulta]="datos" /> }
      </section>
    </div>
    <app-dialogo [titulo]="(editando() ? 'Editar ' : 'Agregar ') + texto().singular" [abierto]="abierto()" (cerrar)="abierto.set(false)">
      <app-error-envio [error]="envio.error()" />
      @if (tipo() === 'carreras') {
        <app-campo para="e-uni" etiqueta="Unidad" [error]="envio.campos()['idUnidad']">
          <select id="e-uni" [(ngModel)]="d.idPadre"><option [ngValue]="null">Elige la unidad</option>@for (u of unidades(); track u.id) { <option [ngValue]="u.id">{{ u.nombre }}</option> }</select></app-campo>
      }
      @if (tipo() === 'asignaturas') {
        <app-campo para="e-car" etiqueta="Carrera" [error]="envio.campos()['idCarrera']">
          <select id="e-car" [(ngModel)]="d.idPadre"><option [ngValue]="null">Elige la carrera</option>@for (c of carreras(); track c.id) { <option [ngValue]="c.id">{{ c.nombre }}</option> }</select></app-campo>
      }
      @if (tipo() !== 'unidades') { <app-campo para="e-cod" etiqueta="Código" [error]="envio.campos()['codigo']"><input id="e-cod" [(ngModel)]="d.codigo" /></app-campo> }
      <app-campo para="e-nom" etiqueta="Nombre" [error]="envio.campos()['nombre']"><input id="e-nom" [(ngModel)]="d.nombre" /></app-campo>
      @if (tipo() === 'asignaturas') { <app-campo para="e-sem" etiqueta="Semestre" [error]="envio.campos()['nivel']"><input id="e-sem" type="number" min="1" inputmode="numeric" [(ngModel)]="d.nivel" /></app-campo> }
      <ng-container pie>
        <button type="button" class="btn btn-secundario" (click)="abierto.set(false)">Cancelar</button>
        <button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="guardar()">{{ editando() ? 'Guardar' : 'Agregar' }}</button>
      </ng-container>
    </app-dialogo>
  `,
})
export class Estructura {
  private readonly api = inject(Catalogos);
  private readonly confirmacion = inject(Confirmacion);
  private readonly mensajes = inject(Mensajes);
  protected readonly tipos = TIPOS;
  protected readonly textos = TEXTOS;
  protected readonly tipo = signal<TipoEstructura>('asignaturas');
  protected readonly texto = computed(() => TEXTOS[this.tipo()]);
  protected readonly datos = new Consulta(() => forkJoin({ unidades: this.api.unidades(), carreras: this.api.carreras(), asignaturas: this.api.asignaturas() }));
  protected readonly envio = new Envio();
  protected readonly abierto = signal(false);
  protected readonly editando = signal<number | undefined>(undefined);
  private readonly padreActual = signal<number | null>(null);
  /** Las desactivadas no se ofrecen, salvo la que ya tiene el registro que se edita. */
  protected readonly unidades = computed(() => (this.datos.datos()?.unidades ?? []).filter((u) => u.activo || u.id === this.padreActual()));
  protected readonly carreras = computed(() => (this.datos.datos()?.carreras ?? []).filter((c) => c.activo || c.id === this.padreActual()));
  protected readonly filas = computed<Fila[]>(() => {
    const e = this.datos.datos();
    if (!e) return [];
    if (this.tipo() === 'unidades') return e.unidades.map((u) => ({ ...u, codigo: '', detalle: '', idPadre: null, nivel: null }));
    if (this.tipo() === 'carreras') return e.carreras.map((c) => ({ ...c, detalle: c.unidad, idPadre: c.idUnidad, nivel: null }));
    return e.asignaturas.map((a) => ({ ...a, detalle: `${a.carrera} · ${a.nivel}.º semestre`, idPadre: a.idCarrera }));
  });
  protected d: { codigo: string; nombre: string; idPadre: number | null; nivel: number | null } = { codigo: '', nombre: '', idPadre: null, nivel: null };

  constructor() { this.datos.cargar(); }

  protected tecla(ev: KeyboardEvent): void {
    const i = TIPOS.indexOf(this.tipo());
    const j = ev.key === 'ArrowRight' ? (i + 1) % 3 : ev.key === 'ArrowLeft' ? (i + 2) % 3 : -1;
    if (j < 0) return;
    ev.preventDefault();
    this.tipo.set(TIPOS[j]);
    setTimeout(() => document.getElementById('tab-' + TIPOS[j])?.focus());
  }
  protected abrir(x?: Fila): void {
    this.padreActual.set(x?.idPadre ?? null);
    const unica = this.tipo() === 'carreras' && this.unidades().length === 1 ? this.unidades()[0].id : null;
    this.d = { codigo: x?.codigo ?? '', nombre: x?.nombre ?? '', idPadre: x?.idPadre ?? unica, nivel: x?.nivel ?? null };
    this.editando.set(x?.id);
    this.envio.limpiar();
    this.abierto.set(true);
  }
  protected guardar(): void {
    const { codigo, nombre, idPadre, nivel } = this.d;
    const tipo = this.tipo();
    const edicion = tipo === 'unidades' ? { nombre } : tipo === 'carreras' ? { idUnidad: idPadre, codigo, nombre } : { idCarrera: idPadre, codigo, nombre, nivel };
    void this.envio.hacer(this.api.guardar(tipo, edicion, this.editando()), () => {
      this.abierto.set(false);
      const s = this.texto().singular;
      this.mensajes.exito(this.editando() ? 'Cambios guardados.' : `${s[0].toUpperCase()}${s.slice(1)} agregada.`);
      this.datos.cargar();
    });
  }
  protected async estado(x: Fila): Promise<void> {
    if (x.activo && !(await this.confirmacion.pedir({ titulo: `Desactivar ${this.texto().singular}`, mensaje: `${x.nombre}: ${this.texto().desactivar}`, confirmar: 'Desactivar', peligro: true }))) return;
    this.api.cambiarEstado(this.tipo(), x.id, !x.activo).subscribe({
      next: () => { this.mensajes.exito(x.activo ? 'Desactivada.' : 'Reactivada.'); this.datos.cargar(); },
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
