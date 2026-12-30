import { Component, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiAyudantias } from '../../api/ayudantias';
import { Envio } from '../../api/consulta';
import type { Ayudantia } from '../../api/tipos';
import { descargar } from '../../ui/archivos';
import { Campo } from '../../ui/campo';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { hoy } from '../../ui/plazos';

/** Pide el reporte de actividades aprobadas y horas de un rango de fechas (CU-45; RF-040). */
@Component({
  selector: 'app-reporte-de-horas',
  imports: [FormsModule, Campo, Dialogo, ErrorEnvio, Icono],
  template: `
    <button type="button" class="btn btn-secundario" (click)="abrir()"><app-icono nombre="download" />Reporte de horas</button>
    <app-dialogo titulo="Reporte de horas" [abierto]="abierto()" (cerrar)="abierto.set(false)">
      <app-error-envio [error]="envio.error()" />
      <p>Incluye las actividades aprobadas entre estas fechas.</p>
      <div class="rejilla-2">
        <app-campo para="h-des" etiqueta="Desde" [error]="envio.campos()['desde']"><input id="h-des" type="date" [(ngModel)]="desde" /></app-campo>
        <app-campo para="h-has" etiqueta="Hasta" [error]="envio.campos()['hasta']"><input id="h-has" type="date" [(ngModel)]="hasta" /></app-campo>
      </div>
      <ng-container pie><button type="button" class="btn btn-secundario" (click)="abierto.set(false)">Cancelar</button><button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="bajar()">Descargar</button></ng-container>
    </app-dialogo>
  `,
})
export class ReporteDeHoras {
  readonly ayudantia = input.required<Ayudantia>();
  private readonly api = inject(ApiAyudantias);
  protected readonly abierto = signal(false);
  protected readonly envio = new Envio();
  protected desde = '';
  protected hasta = '';

  /** Propone toda la ayudantía, hasta hoy. */
  protected abrir(): void {
    const a = this.ayudantia();
    this.desde = a.fechaInicio;
    this.hasta = [hoy(), a.periodoHasta].sort()[0];
    if (this.hasta < this.desde) this.hasta = this.desde;
    this.envio.limpiar();
    this.abierto.set(true);
  }

  protected bajar(): void {
    if (this.envio.rechazar({ ...(!this.desde && { desde: 'Indica la fecha.' }), ...(!this.hasta && { hasta: 'Indica la fecha.' }) })) return;
    void this.envio.hacer(this.api.reporteDeHoras(this.ayudantia().id, this.desde, this.hasta), (pdf) => {
      this.abierto.set(false);
      descargar(pdf, `Horas de ${this.ayudantia().estudiante}.pdf`);
    });
  }
}
