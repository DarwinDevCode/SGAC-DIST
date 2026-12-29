import { DecimalPipe } from '@angular/common';
import { Component, input, linkedSignal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import type { CierreDeAsignatura, OrdenDeMerito, PuestoDeMerito } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Insignia } from '../../ui/insignia';

/** Tabla del orden de mérito. Si hay empates, la comisión los ordena y elige el criterio (RF-024). */
@Component({
  selector: 'app-puestos',
  imports: [FormsModule, DecimalPipe, Campo, Insignia],
  template: `
    @let v = vista();
    <div class="tabla-contenedor"><table class="tabla tabla-tarjetas">
      <caption class="sr-only">Orden de mérito de {{ asignatura() }}</caption>
      <thead><tr><th scope="col" class="num">Puesto</th><th scope="col">Estudiante</th>@for (c of componentes(); track c.id) { <th scope="col" class="num">{{ c.nombre }}</th> }<th scope="col" class="num">Total</th><th scope="col">Resultado</th></tr></thead>
      <tbody>
        @for (p of puestos(); track p.idPostulacion; let i = $index) {
          <tr><td data-etiqueta="Puesto" class="num">{{ i + 1 }}</td>
            <th scope="row"><div>{{ p.estudiante }}@if (p.criterio) { <span class="sub">Empate resuelto por: {{ p.criterio }}</span> }
              @if (empate(p); as e) { <span class="mover"><span class="sub">Empate por resolver</span>
                <button type="button" class="btn btn-texto btn-pequeno" [disabled]="puestoEnEmpate(e, p) === 0" (click)="mover(p, -1)" [attr.aria-label]="'Subir a ' + p.estudiante">Subir</button>
                <button type="button" class="btn btn-texto btn-pequeno" [disabled]="puestoEnEmpate(e, p) === e.length - 1" (click)="mover(p, 1)" [attr.aria-label]="'Bajar a ' + p.estudiante">Bajar</button></span> }</div></th>
            @for (x of p.puntajes; track x.idComponente; let j = $index) { <td [attr.data-etiqueta]="componentes()[j].nombre" class="num">{{ x.puntaje | number: '1.2-2' }}</td> }
            <td data-etiqueta="Total" class="num"><strong>{{ p.total | number: '1.2-2' }}</strong></td><td data-etiqueta="Resultado"><app-insignia [clave]="'postulacion.' + v.puestos[i].resultado" /></td></tr>
        }
      </tbody></table></div>
    @if (v.empates.length) {
      <div class="criterios pila">
        @for (e of v.empates; track $index; let i = $index) {
          <app-campo [para]="'criterio-' + i" [etiqueta]="'Criterio para el empate entre ' + nombres(e)" [error]="errores()['desempates[' + i + ']']">
            <select [id]="'criterio-' + i" [ngModel]="criterios()[i]" (ngModelChange)="elegir(i, $event)" [ngModelOptions]="{ standalone: true }"><option [ngValue]="undefined">Elige un criterio</option>@for (c of v.criterios; track c.id) { <option [ngValue]="c.id">{{ c.descripcion }}</option> }</select></app-campo>
        }
      </div>
    }
  `,
  styles: `
    .mover { display: flex; align-items: center; gap: 4px; flex-wrap: wrap; }
    .criterios { padding: 14px var(--hoja) var(--e4); border-top: var(--borde); }
    app-campo { max-width: 560px; }
  `,
})
export class Puestos {
  readonly vista = input.required<OrdenDeMerito>();
  readonly componentes = input.required<{ id: number; nombre: string }[]>();
  readonly asignatura = input.required<string>();
  readonly errores = input<Record<string, string>>({});
  protected readonly puestos = linkedSignal<PuestoDeMerito[]>(() => this.vista().puestos);
  /** El criterio elegido para cada empate, en el orden en que llegan. */
  protected readonly criterios = linkedSignal<OrdenDeMerito, Record<number, number | undefined>>({ source: this.vista, computation: () => ({}) });

  /** Los empates sin criterio, por campo. */
  pendientes(): Record<string, string> {
    return Object.fromEntries(this.vista().empates.flatMap((_, i) => (this.criterios()[i] ? [] : [[`desempates[${i}]`, 'Elige el criterio con el que se resolvió el empate.']])));
  }

  pedido(): CierreDeAsignatura {
    return { orden: this.puestos().map((p) => p.idPostulacion), desempates: this.vista().empates.map((e, i) => ({ idPostulacion: e[0], idCriterio: this.criterios()[i]! })) };
  }

  ganadores(): string[] { return this.puestos().filter((_, i) => this.vista().puestos[i].resultado === 'GANADORA').map((p) => p.estudiante); }

  protected empate(p: PuestoDeMerito): number[] | undefined { return this.vista().empates.find((e) => e.includes(p.idPostulacion)); }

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
}
