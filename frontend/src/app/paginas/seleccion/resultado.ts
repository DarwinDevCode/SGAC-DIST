import { DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, linkedSignal, output, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Consulta, Envio } from '../../api/consulta';
import { ApiSeleccion } from '../../api/seleccion';
import { leerProblema } from '../../api/problema';
import type { ConcursoDeAsignatura, OrdenDeMerito, PuestoDeMerito } from '../../api/tipos';
import { descargar } from '../../ui/archivos';
import { Campo } from '../../ui/campo';
import { Confirmacion } from '../../ui/confirmacion';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';

/** Orden de mérito: lo que falta para cerrar, los empates que decide la comisión y el resultado (CU-27; RF-024). */
@Component({
  selector: 'app-resultado',
  imports: [FormsModule, DecimalPipe, Campo, ErrorEnvio, Espera, Icono, Insignia],
  template: `
    <section class="hoja" aria-labelledby="t-res">
      <div class="hoja-cab"><h2 id="t-res">Orden de mérito</h2>
        @if (consulta.datos(); as v) { @if (v.estado !== 'ACTIVA') { <button type="button" class="btn btn-secundario" (click)="descargarActa()"><app-icono nombre="download" />Descargar acta</button> } }</div>
      @if (consulta.datos(); as v) {
        @if (v.impedimentos.length) {
          <div class="hoja-cuerpo"><p>Para cerrar la calificación falta:</p><ul class="falta">@for (x of v.impedimentos; track x) { <li><app-icono nombre="circle" [tamano]="12" />{{ x }}</li> }</ul></div>
        } @else {
          @if (puestos().length) {
            <div class="tabla-contenedor"><table class="tabla tabla-tarjetas">
              <caption class="sr-only">Orden de mérito de {{ concurso().asignatura }}</caption>
              <thead><tr><th scope="col" class="num">Puesto</th><th scope="col">Estudiante</th>@for (c of concurso().componentes; track c.id) { <th scope="col" class="num">{{ c.nombre }}</th> }<th scope="col" class="num">Total</th><th scope="col">Resultado</th></tr></thead>
              <tbody>
                @for (p of puestos(); track p.idPostulacion; let i = $index) {
                  <tr><td data-etiqueta="Puesto" class="num">{{ i + 1 }}</td>
                    <th scope="row">{{ p.estudiante }}@if (p.criterio) { <span class="sub">Empate resuelto por: {{ p.criterio }}</span> }
                      @if (empate(p); as e) { <span class="mover"><span class="sub">Empate por resolver</span>
                        <button type="button" class="btn btn-texto btn-pequeno" [disabled]="puestoEnEmpate(e, p) === 0" (click)="mover(p, -1)" [attr.aria-label]="'Subir a ' + p.estudiante">Subir</button>
                        <button type="button" class="btn btn-texto btn-pequeno" [disabled]="puestoEnEmpate(e, p) === e.length - 1" (click)="mover(p, 1)" [attr.aria-label]="'Bajar a ' + p.estudiante">Bajar</button></span> }</th>
                    @for (x of p.puntajes; track x.idComponente; let j = $index) { <td [attr.data-etiqueta]="concurso().componentes[j].nombre" class="num">{{ x.puntaje | number: '1.2-2' }}</td> }
                    <td data-etiqueta="Total" class="num"><strong>{{ p.total | number: '1.2-2' }}</strong></td><td data-etiqueta="Resultado"><app-insignia [clave]="'postulacion.' + v.puestos[i].resultado" /></td></tr>
                }
              </tbody></table></div>
          } @else { <p class="hoja-cuerpo">No hay postulantes que evaluar{{ v.estado === 'ACTIVA' ? '. Al cerrar, el concurso quedará desierto' : '' }}.</p> }
          @if (v.estado === 'ACTIVA') {
            <div class="pie pila">
              @for (e of v.empates; track $index; let i = $index) {
                <app-campo [para]="'criterio-' + i" [etiqueta]="'Criterio para el empate entre ' + nombres(e)" [error]="envio.campos()['desempates[' + i + ']']">
                  <select [id]="'criterio-' + i" [ngModel]="criterios()[i]" (ngModelChange)="elegir(i, $event)"><option [ngValue]="undefined">Elige un criterio</option>@for (c of v.criterios; track c.id) { <option [ngValue]="c.id">{{ c.descripcion }}</option> }</select></app-campo>
              }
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
    .mover { display: flex; align-items: center; gap: 4px; flex-wrap: wrap; }
    .pie { padding: 14px var(--hoja) var(--e4); border-top: var(--borde); }
    app-campo { max-width: 560px; }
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
  protected readonly puestos = linkedSignal<PuestoDeMerito[]>(() => this.consulta.datos()?.puestos ?? []);
  /** El criterio elegido para cada empate, en el orden en que llegan. */
  protected readonly criterios = signal<Record<number, number | undefined>>({});
  private readonly id = computed(() => this.concurso().id);

  constructor() { effect(() => { this.id(); untracked(() => this.consulta.cargar()); }); }

  protected empate(p: PuestoDeMerito): number[] | undefined { return this.consulta.datos()?.empates.find((e) => e.includes(p.idPostulacion)); }

  protected puestoEnEmpate(empate: number[], p: PuestoDeMerito): number { return this.puestos().filter((x) => empate.includes(x.idPostulacion)).findIndex((x) => x.idPostulacion === p.idPostulacion); }

  protected nombres(empate: number[]): string { return this.puestos().filter((p) => empate.includes(p.idPostulacion)).map((p) => p.estudiante).join(' y '); }

  protected mover(p: PuestoDeMerito, cambio: -1 | 1): void {
    this.puestos.update((lista) => {
      const i = lista.findIndex((x) => x.idPostulacion === p.idPostulacion);
      const nueva = [...lista];
      [nueva[i], nueva[i + cambio]] = [nueva[i + cambio], nueva[i]];
      return nueva;
    });
  }

  protected elegir(i: number, idCriterio: number | undefined): void { this.criterios.update((c) => ({ ...c, [i]: idCriterio })); }

  protected descargarActa(): void {
    this.api.acta(this.concurso().id).subscribe({ next: (b) => descargar(b, `Acta ${this.concurso().asignatura}.pdf`), error: (x) => this.mensajes.error(leerProblema(x).mensaje) });
  }

  protected async cerrar(v: OrdenDeMerito): Promise<void> {
    const pendientes = v.empates.flatMap((_, i) => (this.criterios()[i] ? [] : [[`desempates[${i}]`, 'Elige el criterio con el que se resolvió el empate.']]));
    if (this.envio.rechazar(Object.fromEntries(pendientes))) return;
    const ganan = this.puestos().filter((_, i) => v.puestos[i].resultado === 'GANADORA').map((p) => p.estudiante);
    const si = await this.confirmacion.pedir({
      titulo: 'Cerrar la calificación',
      mensaje: ganan.length ? `${ganan.length === 1 ? 'Gana' : 'Ganan'} ${ganan.join(' y ')} en ${this.concurso().asignatura}.` : `El concurso de ${this.concurso().asignatura} quedará desierto.`,
      aviso: 'Ya no se podrá calificar. Los postulantes conocerán el resultado cuando el coordinador lo publique.', irreversible: true, confirmar: 'Cerrar',
    });
    if (!si) return;
    const pedido = { orden: this.puestos().map((p) => p.idPostulacion), desempates: v.empates.map((e, i) => ({ idPostulacion: e[0], idCriterio: this.criterios()[i]! })) };
    void this.envio.hacer(this.api.cerrar(this.concurso().id, pedido), (r) => { this.consulta.datos.set(r); this.mensajes.exito('Calificación cerrada.'); this.cerrada.emit(); });
  }
}
