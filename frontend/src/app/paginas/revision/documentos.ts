import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, linkedSignal, output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Envio } from '../../api/consulta';
import { leerProblema } from '../../api/problema';
import { ApiRevision } from '../../api/revision';
import type { DocumentoPorRevisar, DocumentoRevisado, RevisionDePostulacion } from '../../api/tipos';
import { descargar, tamano } from '../../ui/archivos';
import { Campo } from '../../ui/campo';
import { ErrorEnvio } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';

type Decisiones = Record<number, { estado: 'APROBADO' | 'OBSERVADO' | ''; observacion: string }>;

/** Documentos de una postulación. El coordinador aprueba u observa cada uno y guarda toda la revisión junta (CU-20; RF-014). */
@Component({
  selector: 'app-documentos-revision',
  imports: [FormsModule, DatePipe, Insignia, Icono, Campo, ErrorEnvio],
  template: `
    <section class="hoja" aria-labelledby="t-docs">
      <div class="hoja-cab"><h2 id="t-docs">Documentos</h2></div>
      <ul class="lista">
        @for (d of postulacion().documentos; track d.id) {
          <li>
            <div class="crece"><p class="fuerte">{{ d.tipo }}</p><p class="texto-sec pequeno archivo">{{ d.nombre }} ({{ tamano(d.tamano) }})</p>
              @if (d.observacion && decisiones()[d.id].estado !== 'OBSERVADO') { <p class="observacion">{{ d.observacion }}</p> }
              @if (d.revisor) { <p class="texto-sec pequeno">{{ d.revisor }}, {{ d.revisadoEn | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}</p> }</div>
            <div class="fila"><app-insignia [clave]="'documento.' + d.estado" />
              <button type="button" class="btn btn-secundario btn-pequeno" (click)="bajar(d)" [attr.aria-label]="'Descargar ' + d.tipo"><app-icono nombre="download" />Descargar</button></div>
            @if (editable()) {
              <div class="decision pila-8">
                <fieldset class="fila">
                  <legend class="sr-only">Revisión de {{ d.tipo }}</legend>
                  <label class="opcion"><input type="radio" [name]="'doc-' + d.id" value="APROBADO" [checked]="decisiones()[d.id].estado === 'APROBADO'" (change)="decidir(d.id, { estado: 'APROBADO' })" />Aprobar</label>
                  <label class="opcion"><input type="radio" [name]="'doc-' + d.id" value="OBSERVADO" [checked]="decisiones()[d.id].estado === 'OBSERVADO'" (change)="decidir(d.id, { estado: 'OBSERVADO' })" />Observar</label>
                </fieldset>
                @if (decisiones()[d.id].estado === 'OBSERVADO') {
                  <app-campo [para]="'obs-' + d.id" etiqueta="Qué debe corregir" [error]="envio.campos()['documentos[' + d.id + ']']">
                    <textarea [id]="'obs-' + d.id" [name]="'obs-' + d.id" maxlength="500" [ngModel]="decisiones()[d.id].observacion" (ngModelChange)="decidir(d.id, { observacion: $event })"></textarea></app-campo>
                }
              </div>
            }
          </li>
        }
      </ul>
      @if (editable()) {
        <div class="pie pila-8">
          <app-error-envio [error]="envio.error()" />
          <button type="button" class="btn btn-primario" [disabled]="!cambios().length || envio.enviando()" (click)="guardar()">Guardar revisión</button>
        </div>
      }
    </section>
  `,
  styles: `
    .lista > li { flex-wrap: wrap; }
    .archivo { overflow-wrap: anywhere; }
    .observacion { margin-top: 6px; padding: 8px 12px; background: var(--aviso-50); border-radius: var(--radio); font-size: var(--t-dato); }
    .decision { flex: 1 1 100%; }
    fieldset { border: none; margin: 0; padding: 0; gap: 4px var(--e5); }
    .pie { padding: 14px var(--hoja); border-top: var(--borde); align-items: flex-start; }
  `,
})
export class DocumentosRevision {
  readonly postulacion = input.required<RevisionDePostulacion>();
  readonly editable = input(false);
  readonly guardada = output<RevisionDePostulacion>();
  private readonly api = inject(ApiRevision);
  private readonly mensajes = inject(Mensajes);
  protected readonly envio = new Envio();
  protected readonly tamano = tamano;
  protected readonly decisiones = linkedSignal<Decisiones>(() => Object.fromEntries(this.postulacion().documentos.map((d) =>
    [d.id, { estado: d.estado === 'PENDIENTE' ? '' : d.estado, observacion: d.observacion ?? '' }])));
  /** Solo lo que se decidió o cambió desde la última revisión. */
  protected readonly cambios = computed<DocumentoRevisado[]>(() => this.postulacion().documentos.flatMap((d) => {
    const { estado, observacion } = this.decisiones()[d.id];
    if (!estado || (estado === d.estado && (estado === 'APROBADO' || observacion.trim() === d.observacion))) return [];
    return [{ id: d.id, estado, observacion: estado === 'OBSERVADO' ? observacion : null }];
  }));

  protected decidir(id: number, cambio: Partial<Decisiones[number]>): void {
    this.decisiones.update((d) => ({ ...d, [id]: { ...d[id], ...cambio } }));
  }

  protected guardar(): void {
    const sinTexto = this.cambios().filter((c) => c.estado === 'OBSERVADO' && !c.observacion?.trim());
    if (this.envio.rechazar(Object.fromEntries(sinTexto.map((c) => [`documentos[${c.id}]`, 'Escribe qué debe corregir.'])))) return;
    void this.envio.hacer(this.api.revisarDocumentos(this.postulacion().id, this.cambios()), (p) => {
      this.guardada.emit(p);
      this.mensajes.exito('Revisión guardada.');
    });
  }

  protected bajar(d: DocumentoPorRevisar): void {
    this.api.documento(this.postulacion().id, d.id).subscribe({
      next: (contenido) => descargar(contenido, d.nombre),
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
