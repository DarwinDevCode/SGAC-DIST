import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Catalogos } from '../../api/catalogos';
import { Consulta, Envio } from '../../api/consulta';
import { leerProblema } from '../../api/problema';
import type { Periodo } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Confirmacion } from '../../ui/confirmacion';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';

/** Períodos académicos (CU-07; RF-005). */
@Component({
  selector: 'app-periodos',
  imports: [FormsModule, DatePipe, Icono, Dialogo, Campo, Espera, ErrorEnvio, Insignia],
  template: `
    <div class="encabezado-vista">
      <div><h1>Períodos académicos</h1></div>
      <button type="button" class="btn btn-primario" (click)="abrir()"><app-icono nombre="plus" />Registrar período</button>
    </div>
    <div class="hoja">
      @if (periodos.datos(); as lista) {
        @if (lista.length) {
          <div class="tabla-contenedor"><table class="tabla tabla-tarjetas"><caption class="sr-only">Períodos académicos</caption>
            <thead><tr><th scope="col">Período</th><th scope="col">Inicio</th><th scope="col">Fin</th><th scope="col">Estado</th><th scope="col" class="acciones"><span class="sr-only">Acciones</span></th></tr></thead>
            <tbody>
              @for (p of lista; track p.id) {
                <tr>
                  <td><strong>{{ p.nombre }}</strong></td><td data-etiqueta="Inicio">{{ p.fechaInicio | date: 'dd/MM/yyyy' }}</td><td data-etiqueta="Fin">{{ p.fechaFin | date: 'dd/MM/yyyy' }}</td>
                  <td data-etiqueta="Estado">@if (p.vigente) { <app-insignia clave="periodo.vigente" /> } @else { <span class="texto-sec">—</span> }</td>
                  <td class="acciones">
                    <button type="button" class="btn btn-texto btn-pequeno" (click)="abrir(p)" [attr.aria-label]="'Editar ' + p.nombre">Editar</button>
                    @if (!p.vigente) { <button type="button" class="btn btn-texto btn-pequeno" (click)="vigente(p)" [attr.aria-label]="'Marcar ' + p.nombre + ' como vigente'">Marcar como vigente</button> }
                  </td>
                </tr>
              }
            </tbody>
          </table></div>
        } @else { <div class="vacio"><p>Todavía no hay períodos.</p></div> }
      } @else { <app-espera [consulta]="periodos" /> }
    </div>
    <app-dialogo [titulo]="editando() ? 'Editar período' : 'Registrar período'" [abierto]="abierto()" (cerrar)="abierto.set(false)">
      <app-error-envio [error]="envio.error()" />
      <app-campo para="p-nom" etiqueta="Nombre" ayuda="Por ejemplo, 2027-2028 (I)" [error]="envio.campos()['nombre']"><input id="p-nom" [(ngModel)]="d.nombre" /></app-campo>
      <div class="rejilla-2">
        <app-campo para="p-ini" etiqueta="Inicio" [error]="envio.campos()['fechaInicio']"><input id="p-ini" type="date" [(ngModel)]="d.fechaInicio" /></app-campo>
        <app-campo para="p-fin" etiqueta="Fin" [error]="envio.campos()['fechaFin']"><input id="p-fin" type="date" [(ngModel)]="d.fechaFin" /></app-campo>
      </div>
      <ng-container pie>
        <button type="button" class="btn btn-secundario" (click)="abierto.set(false)">Cancelar</button>
        <button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="guardar()">{{ editando() ? 'Guardar' : 'Registrar período' }}</button>
      </ng-container>
    </app-dialogo>
  `,
})
export class Periodos {
  private readonly api = inject(Catalogos);
  private readonly confirmacion = inject(Confirmacion);
  private readonly mensajes = inject(Mensajes);
  protected readonly periodos = new Consulta(() => this.api.periodos());
  protected readonly envio = new Envio();
  protected readonly abierto = signal(false);
  protected readonly editando = signal<number | undefined>(undefined);
  protected d = { nombre: '', fechaInicio: '', fechaFin: '' };
  private readonly actual = computed(() => this.periodos.datos()?.find((p) => p.vigente));

  constructor() { this.periodos.cargar(); }

  protected abrir(p?: Periodo): void {
    this.d = { nombre: p?.nombre ?? '', fechaInicio: p?.fechaInicio ?? '', fechaFin: p?.fechaFin ?? '' };
    this.editando.set(p?.id);
    this.envio.limpiar();
    this.abierto.set(true);
  }
  protected guardar(): void {
    const edicion = { nombre: this.d.nombre, fechaInicio: this.d.fechaInicio || null, fechaFin: this.d.fechaFin || null };
    void this.envio.hacer(this.api.guardarPeriodo(edicion, this.editando()), () => {
      this.abierto.set(false);
      this.mensajes.exito(this.editando() ? 'Período actualizado.' : 'Período registrado.');
      this.periodos.cargar();
    });
  }
  protected async vigente(p: Periodo): Promise<void> {
    const anterior = this.actual();
    const ok = await this.confirmacion.pedir({ titulo: 'Marcar como vigente', mensaje: `${anterior ? `${anterior.nombre} dejará de ser el período vigente. ` : ''}${p.nombre} pasará a ser el período vigente.`, confirmar: 'Marcar como vigente' });
    if (!ok) return;
    this.api.marcarVigente(p.id).subscribe({
      next: () => { this.mensajes.exito('Período vigente actualizado.'); this.periodos.cargar(); },
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
