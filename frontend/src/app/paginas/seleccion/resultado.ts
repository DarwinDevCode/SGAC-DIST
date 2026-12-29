import { Component, computed, effect, inject, input, output, untracked, viewChild } from '@angular/core';
import { Consulta, Envio } from '../../api/consulta';
import { ApiSeleccion } from '../../api/seleccion';
import { leerProblema } from '../../api/problema';
import type { ConcursoDeAsignatura, OrdenDeMerito } from '../../api/tipos';
import { descargar } from '../../ui/archivos';
import { Confirmacion } from '../../ui/confirmacion';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Mensajes } from '../../ui/mensajes';
import { Puestos } from './puestos';

/** Orden de mérito: lo que falta para cerrar, los empates que decide la comisión y el resultado (CU-27; RF-024). */
@Component({
  selector: 'app-resultado',
  imports: [ErrorEnvio, Espera, Icono, Puestos],
  template: `
    <section class="hoja" aria-labelledby="t-res">
      <div class="hoja-cab"><h2 id="t-res">Orden de mérito</h2>
        @if (consulta.datos(); as v) { @if (v.estado !== 'ACTIVA') { <button type="button" class="btn btn-secundario" (click)="descargarActa()"><app-icono nombre="download" />Descargar acta</button> } }</div>
      @if (consulta.datos(); as v) {
        @if (v.impedimentos.length) {
          <div class="hoja-cuerpo"><p>Para cerrar la calificación falta:</p><ul class="falta">@for (x of v.impedimentos; track x) { <li><app-icono nombre="circle" [tamano]="12" />{{ x }}</li> }</ul></div>
        } @else {
          @if (v.puestos.length) {
            <app-puestos [vista]="v" [componentes]="concurso().componentes" [asignatura]="concurso().asignatura" [errores]="envio.campos()" />
          } @else { <p class="hoja-cuerpo">No hay postulantes que evaluar{{ v.estado === 'ACTIVA' ? '. Al cerrar, el concurso quedará desierto' : '' }}.</p> }
          @if (v.estado === 'ACTIVA') {
            <div class="pie pila">
              <app-error-envio [error]="envio.error()" />
              <div><button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="cerrar(v)">Cerrar la calificación</button></div>
            </div>
          }
        }
      } @else { <app-espera [consulta]="consulta" /> }
    </section>
  `,
  styles: `
    .falta { list-style: none; margin: 6px 0 0; padding: 0; font-size: var(--t-dato); }
    .falta li { display: flex; align-items: center; gap: 8px; padding: 3px 0; }
    .falta app-icono { color: var(--neutro-500); }
    .pie { padding: 14px var(--hoja) var(--e4); border-top: var(--borde); }
  `,
})
export class Resultado {
  readonly concurso = input.required<ConcursoDeAsignatura>();
  readonly cerrada = output<void>();
  private readonly api = inject(ApiSeleccion);
  private readonly mensajes = inject(Mensajes);
  private readonly confirmacion = inject(Confirmacion);
  protected readonly envio = new Envio();
  protected readonly consulta = new Consulta<OrdenDeMerito>(() => this.api.ordenDeMerito(this.concurso().id));
  private readonly puestos = viewChild(Puestos);
  private readonly id = computed(() => this.concurso().id);

  constructor() { effect(() => { this.id(); untracked(() => this.consulta.cargar()); }); }

  protected descargarActa(): void {
    this.api.acta(this.concurso().id).subscribe({ next: (b) => descargar(b, `Acta ${this.concurso().asignatura}.pdf`), error: (x) => this.mensajes.error(leerProblema(x).mensaje) });
  }

  protected async cerrar(v: OrdenDeMerito): Promise<void> {
    const tabla = this.puestos();
    if (this.envio.rechazar(tabla?.pendientes() ?? {})) return;
    const ganan = tabla?.ganadores() ?? [];
    const si = await this.confirmacion.pedir({
      titulo: 'Cerrar la calificación',
      mensaje: ganan.length ? `${ganan.length === 1 ? 'Gana' : 'Ganan'} ${ganan.join(' y ')} en ${this.concurso().asignatura}.` : `El concurso de ${this.concurso().asignatura} quedará desierto.`,
      aviso: 'Después solo se podrá corregir, con un motivo. Los postulantes conocerán el resultado cuando el coordinador lo publique.', irreversible: true, confirmar: 'Cerrar',
    });
    if (!si) return;
    const pedido = tabla?.pedido() ?? { orden: [], desempates: [] };
    void this.envio.hacer(this.api.cerrar(this.concurso().id, pedido), (r) => { this.consulta.datos.set(r); this.mensajes.exito('Calificación cerrada.'); this.cerrada.emit(); });
  }
}
