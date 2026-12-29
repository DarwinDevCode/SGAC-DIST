import { Component, inject, input, output, signal } from '@angular/core';
import { Envio } from '../../api/consulta';
import { ApiConvocatorias } from '../../api/convocatorias';
import type { Convocatoria } from '../../api/tipos';
import { CamposResolucion, resolucionNueva } from '../../ui/campos-resolucion';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio } from '../../ui/espera';
import { Mensajes } from '../../ui/mensajes';

/** Publica los resultados con la resolución que los aprueba (CU-29; RF-026). */
@Component({
  selector: 'app-publicar-resultados',
  imports: [CamposResolucion, Dialogo, ErrorEnvio],
  template: `
    <app-dialogo titulo="Publicar resultados" [abierto]="abierto()" (cerrar)="abierto.set(false)">
      <app-error-envio [error]="envio.error()" />
      <p>Los postulantes verán su puntaje y recibirán un aviso. Escribe la resolución que aprueba los resultados.</p>
      <app-campos-resolucion [resolucion]="resolucion" [errores]="envio.campos()" />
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
  protected readonly resolucion = resolucionNueva();

  abrir(): void { this.envio.limpiar(); this.abierto.set(true); }

  protected publicar(): void {
    void this.envio.hacer(this.api.publicarResultados(this.convocatoria().id, this.resolucion), (c) => {
      this.abierto.set(false);
      this.mensajes.exito('Resultados publicados.');
      this.publicada.emit(c);
    });
  }
}
