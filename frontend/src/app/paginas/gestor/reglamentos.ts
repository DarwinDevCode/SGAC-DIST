import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Consulta, Envio } from '../../api/consulta';
import { ApiNormativa } from '../../api/normativa';
import { Campo } from '../../ui/campo';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';
import { reglamentoVacio } from './contenido';

/** Versiones del reglamento de ayudantías (CU-10; RF-050). Una nueva se copia de otra o empieza vacía. */
@Component({
  selector: 'app-reglamentos',
  imports: [FormsModule, RouterLink, DatePipe, Campo, Dialogo, ErrorEnvio, Espera, Icono, Insignia],
  template: `
    <div class="encabezado-vista"><div><h1>Reglamentos</h1></div><button type="button" class="btn btn-primario" (click)="abrir()"><app-icono nombre="plus" />Nueva versión</button></div>
    @if (consulta.datos(); as lista) {
      @if (lista.length) {
        <div class="hoja"><div class="tabla-contenedor"><table class="tabla tabla-tarjetas"><caption class="sr-only">Versiones del reglamento</caption>
          <thead><tr><th scope="col">Versión</th><th scope="col">Estado</th><th scope="col">Rige desde</th><th scope="col">Dejó de regir</th><th scope="col" class="num">Convocatorias</th></tr></thead>
          <tbody>
            @for (r of lista; track r.id) {
              <tr><th scope="row"><a [routerLink]="['/gestor/reglamentos', r.id]">{{ r.nombre }}</a></th><td data-etiqueta="Estado"><app-insignia [clave]="'reglamento.' + r.etapa" /></td>
                <td data-etiqueta="Rige desde">{{ r.vigenteDesde ? (r.vigenteDesde | date: 'dd/MM/yyyy') : '—' }}</td><td data-etiqueta="Dejó de regir">{{ r.vigenteHasta ? (r.vigenteHasta | date: 'dd/MM/yyyy') : '—' }}</td>
                <td data-etiqueta="Convocatorias" class="num">{{ r.convocatorias }}</td></tr>
            }
          </tbody>
        </table></div></div>
      } @else { <div class="vacio"><p>Aún no hay ningún reglamento.</p></div> }
    } @else { <app-espera [consulta]="consulta" /> }
    <app-dialogo titulo="Nueva versión" [abierto]="abierto()" (cerrar)="abierto.set(false)">
      <app-error-envio [error]="envio.error()" />
      <app-campo para="v-nom" etiqueta="Nombre" ayuda="El del reglamento o el de la reforma" [error]="envio.campos()['nombre']"><input id="v-nom" maxlength="150" [(ngModel)]="nombre" /></app-campo>
      <app-campo para="v-ori" etiqueta="Contenido inicial"><select id="v-ori" [(ngModel)]="origen">@for (r of consulta.datos(); track r.id) { <option [ngValue]="r.id">Copia de {{ r.nombre }}</option> }<option [ngValue]="0">Vacío</option></select></app-campo>
      <ng-container pie><button type="button" class="btn btn-secundario" (click)="abierto.set(false)">Cancelar</button><button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="crear()">Crear borrador</button></ng-container>
    </app-dialogo>
  `,
})
export class Reglamentos {
  private readonly api = inject(ApiNormativa);
  private readonly router = inject(Router);
  private readonly mensajes = inject(Mensajes);
  protected readonly consulta = new Consulta(() => this.api.reglamentos());
  protected readonly envio = new Envio();
  protected readonly abierto = signal(false);
  protected nombre = '';
  protected origen = 0;

  constructor() { this.consulta.cargar(); }

  /** Propone copiar la que rige. */
  protected abrir(): void {
    const lista = this.consulta.datos() ?? [];
    this.nombre = '';
    this.origen = (lista.find((r) => r.etapa === 'VIGENTE') ?? lista[0])?.id ?? 0;
    this.envio.limpiar();
    this.abierto.set(true);
  }

  protected crear(): void {
    void this.envio.hacer(this.origen ? this.api.copiar(this.origen, this.nombre) : this.api.crear(reglamentoVacio(this.nombre)), (r) => {
      this.mensajes.exito('Borrador creado.');
      void this.router.navigate(['/gestor/reglamentos', r.id]);
    });
  }
}
