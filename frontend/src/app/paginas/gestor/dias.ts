import { DatePipe } from '@angular/common';
import { Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Consulta, Envio } from '../../api/consulta';
import { ApiNormativa } from '../../api/normativa';
import { leerProblema } from '../../api/problema';
import type { DiaRegistrado, EdicionDeDia } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Confirmacion } from '../../ui/confirmacion';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Mensajes } from '../../ui/mensajes';
import { hoy } from '../../ui/plazos';

/** Feriados y suspensiones que no cuentan en los plazos (CU-12; RF-057). */
@Component({
  selector: 'app-dias-no-laborables',
  imports: [FormsModule, DatePipe, Campo, Dialogo, ErrorEnvio, Espera, Icono],
  template: `
    <div class="encabezado-vista">
      <div><h1>Días no laborables</h1><p class="subtitulo">No cuentan en los plazos que se calculen desde ahora. Las fechas ya publicadas no cambian.</p></div>
      <button type="button" class="btn btn-primario" (click)="abrir()"><app-icono nombre="plus" />Registrar</button>
    </div>
    <div class="hoja">
      <div class="hoja-cab"><div class="fila">
        <button type="button" class="btn btn-secundario btn-pequeno" (click)="anio.set(anio() - 1)" aria-label="Año anterior"><app-icono nombre="chevron-left" /></button>
        <h2 aria-live="polite">{{ anio() }}</h2>
        <button type="button" class="btn btn-secundario btn-pequeno" (click)="anio.set(anio() + 1)" aria-label="Año siguiente"><app-icono nombre="chevron-right" /></button>
      </div></div>
      @if (dias.datos(); as lista) {
        @if (lista.length) {
          <div class="tabla-contenedor" [attr.aria-busy]="dias.cargando()"><table class="tabla tabla-tarjetas"><caption class="sr-only">Días no laborables de {{ anio() }}</caption>
            <thead><tr><th scope="col">Descripción</th><th scope="col">Tipo</th><th scope="col">Fechas</th><th scope="col" class="acciones"><span class="sr-only">Acciones</span></th></tr></thead>
            <tbody>
              @for (d of lista; track d.id) {
                <tr>
                  <th scope="row">{{ d.descripcion }}</th><td data-etiqueta="Tipo">{{ tipos[d.tipo] }}</td>
                  <td data-etiqueta="Fechas">{{ d.desde | date: 'dd/MM/yyyy' }}@if (d.hasta !== d.desde) { al {{ d.hasta | date: 'dd/MM/yyyy' }} }</td>
                  <td class="acciones"><button type="button" class="btn btn-texto btn-pequeno" (click)="abrir(d)" [attr.aria-label]="'Editar ' + d.descripcion">Editar</button>
                    <button type="button" class="btn btn-texto btn-pequeno" (click)="eliminar(d)" [attr.aria-label]="'Eliminar ' + d.descripcion">Eliminar</button></td>
                </tr>
              }
            </tbody>
          </table></div>
        } @else { <div class="vacio"><p>No hay días no laborables registrados en {{ anio() }}.</p></div> }
      } @else { <app-espera [consulta]="dias" /> }
    </div>
    <app-dialogo [titulo]="editando() ? 'Editar días no laborables' : 'Registrar días no laborables'" [abierto]="abierto()" (cerrar)="abierto.set(false)">
      <app-error-envio [error]="envio.error()" />
      <app-campo para="d-tip" etiqueta="Tipo" [error]="envio.campos()['tipo']"><select id="d-tip" [(ngModel)]="d.tipo"><option value="FERIADO">Feriado</option><option value="SUSPENSION">Suspensión de actividades</option></select></app-campo>
      <app-campo para="d-des" etiqueta="Descripción" [error]="envio.campos()['descripcion']"><input id="d-des" maxlength="150" [(ngModel)]="d.descripcion" /></app-campo>
      <div class="rejilla-2">
        <app-campo para="d-ini" etiqueta="Desde" [error]="envio.campos()['desde']"><input id="d-ini" type="date" [(ngModel)]="d.desde" /></app-campo>
        <app-campo para="d-fin" etiqueta="Hasta" [opcional]="true" [error]="envio.campos()['hasta']"><input id="d-fin" type="date" [min]="d.desde ?? ''" [(ngModel)]="d.hasta" /></app-campo>
      </div>
      <ng-container pie>
        <button type="button" class="btn btn-secundario" (click)="abierto.set(false)">Cancelar</button>
        <button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="guardar()">{{ editando() ? 'Guardar' : 'Registrar' }}</button>
      </ng-container>
    </app-dialogo>
  `,
})
export class DiasNoLaborables {
  private readonly api = inject(ApiNormativa);
  private readonly confirmacion = inject(Confirmacion);
  private readonly mensajes = inject(Mensajes);
  protected readonly tipos = { FERIADO: 'Feriado', SUSPENSION: 'Suspensión de actividades' };
  protected readonly anio = signal(Number(hoy().slice(0, 4)));
  protected readonly dias = new Consulta(() => this.api.dias(this.anio()));
  protected readonly envio = new Envio();
  protected readonly abierto = signal(false);
  protected readonly editando = signal<number | undefined>(undefined);
  protected d: EdicionDeDia = this.nuevo();

  constructor() { effect(() => { this.anio(); untracked(() => this.dias.cargar()); }); }

  private nuevo(): EdicionDeDia { return { tipo: 'FERIADO', descripcion: '', desde: null, hasta: null }; }

  protected abrir(x?: DiaRegistrado): void {
    this.d = x ? { tipo: x.tipo, descripcion: x.descripcion, desde: x.desde, hasta: x.hasta === x.desde ? null : x.hasta } : this.nuevo();
    this.editando.set(x?.id);
    this.envio.limpiar();
    this.abierto.set(true);
  }

  protected guardar(): void {
    void this.envio.hacer(this.api.guardarDia({ ...this.d, desde: this.d.desde || null, hasta: this.d.hasta || null }, this.editando()), (x) => {
      this.abierto.set(false);
      this.mensajes.exito(this.editando() ? 'Registro actualizado.' : 'Días no laborables registrados.');
      const anio = Number(x.desde.slice(0, 4));
      if (anio === this.anio()) this.dias.cargar();
      else this.anio.set(anio);
    });
  }

  protected async eliminar(x: DiaRegistrado): Promise<void> {
    if (!(await this.confirmacion.pedir({ titulo: 'Eliminar días no laborables', mensaje: `«${x.descripcion}» volverá a contar en los plazos que se calculen desde ahora.`, confirmar: 'Eliminar', peligro: true }))) return;
    this.api.eliminarDia(x.id).subscribe({
      next: () => { this.mensajes.exito('Registro eliminado.'); this.dias.cargar(); },
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
