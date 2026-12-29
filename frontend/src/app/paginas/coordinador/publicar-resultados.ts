import { Component, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Envio } from '../../api/consulta';
import { ApiConvocatorias } from '../../api/convocatorias';
import type { Convocatoria } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio } from '../../ui/espera';
import { Mensajes } from '../../ui/mensajes';

/** Publica los resultados con la resolución que los aprueba (CU-29; RF-026). */
@Component({
  selector: 'app-publicar-resultados',
  imports: [FormsModule, Campo, Dialogo, ErrorEnvio],
  template: `
    <app-dialogo titulo="Publicar resultados" [abierto]="abierto()" (cerrar)="abierto.set(false)">
      <app-error-envio [error]="envio.error()" />
      <p>Los postulantes verán su puntaje y recibirán un aviso. Escribe la resolución que aprueba los resultados.</p>
      <app-campo para="p-org" etiqueta="Órgano" [error]="envio.campos()['resolucion.organo']"><input id="p-org" name="organo" maxlength="60" [(ngModel)]="organo" /></app-campo>
      <app-campo para="p-num" etiqueta="Número" [error]="envio.campos()['resolucion.numero']"><input id="p-num" name="numero" maxlength="60" [(ngModel)]="numero" /></app-campo>
      <app-campo para="p-fec" etiqueta="Fecha" [error]="envio.campos()['resolucion.fecha']"><input id="p-fec" name="fecha" type="date" [(ngModel)]="fecha" /></app-campo>
      <p class="fuerte">Esta acción no se puede deshacer.</p>
      <ng-container pie>
        <button type="button" class="btn btn-secundario" (click)="abierto.set(false)">Cancelar</button>
        <button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="publicar()">Publicar</button>
      </ng-container>
    </app-dialogo>
  `,
})
export class PublicarResultados {
  readonly convocatoria = input.required<Convocatoria>();
  readonly publicada = output<Convocatoria>();
  private readonly api = inject(ApiConvocatorias);
  private readonly mensajes = inject(Mensajes);
  protected readonly envio = new Envio();
  protected readonly abierto = signal(false);
  protected organo = 'Consejo Directivo';
  protected numero = '';
  protected fecha: string | null = null;

  abrir(): void { this.envio.limpiar(); this.abierto.set(true); }

  protected publicar(): void {
    const resolucion = { organo: this.organo, numero: this.numero, fecha: this.fecha || null };
    void this.envio.hacer(this.api.publicarResultados(this.convocatoria().id, resolucion), (c) => {
      this.abierto.set(false);
      this.mensajes.exito('Resultados publicados.');
      this.publicada.emit(c);
    });
  }
}
