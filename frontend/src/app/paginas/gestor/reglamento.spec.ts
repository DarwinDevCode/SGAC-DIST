import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import type { Reglamento } from '../../api/tipos';
import { reglamentoVacio } from './contenido';
import { PaginaReglamento } from './reglamento';

const REGLAMENTO: Reglamento = {
  id: 5, etapa: 'BORRADOR', vigenteDesde: null, vigenteHasta: null, resolucion: null, origen: 'Reglamento 2024', convocatorias: 0, pendientes: [], huella: 'h1',
  contenido: {
    ...reglamentoVacio('Reforma 2027'),
    requisitos: [{ literal: 'a', descripcion: 'Estar matriculado', articulo: 'Art. 5', obligatorio: true, soloPracticaLaboral: false, responsable: 'COORDINADOR' }],
    documentos: [{ nombre: 'Certificado', obligatorio: true, tamanoMaximoKb: 5120, formatos: ['PDF'], respalda: ['a'] }],
    componentes: [{ nombre: 'Méritos', puntajeMaximo: 20, modo: 'UNICA', rubros: [] }],
    desempate: [{ descripcion: 'Mayor puntaje', componente: 'Méritos' }],
  },
};

describe('PaginaReglamento', () => {
  const abrir = async (r: Reglamento) => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
    const pantalla = TestBed.createComponent(PaginaReglamento);
    pantalla.componentRef.setInput('id', '5');
    pantalla.detectChanges();
    const servidor = TestBed.inject(HttpTestingController);
    servidor.expectOne('/api/v1/normativa/reglamentos/5').flush(r);
    const turno = async () => { await new Promise((x) => setTimeout(x)); await pantalla.whenStable(); };
    await turno();
    const html = pantalla.nativeElement as HTMLElement;
    const boton = (texto: string, raiz: ParentNode = html) => [...raiz.querySelectorAll('button')].find((b) => b.textContent!.trim().startsWith(texto));
    const escribir = async (id: string, valor: string) => { const c = html.querySelector<HTMLInputElement>(`#${id}`)!; c.value = valor; c.dispatchEvent(new Event('input')); await turno(); };
    return { html, servidor, turno, boton, escribir };
  };

  it('al renombrar un requisito o un componente, lo que dependía de él lo sigue', async () => {
    const { servidor, turno, boton, escribir } = await abrir(REGLAMENTO);
    boton('Requisitos')!.click();
    await turno();
    await escribir('q-l0', 'b');
    boton('Calificación')!.click();
    await turno();
    await escribir('k-n0', 'Antecedentes');
    boton('Guardar')!.click();
    const { contenido, huella } = servidor.expectOne((r) => r.method === 'PUT').request.body;
    expect(huella).toBe('h1');
    expect(contenido.documentos[0].respalda).toEqual(['b']);
    expect(contenido.desempate[0].componente).toBe('Antecedentes');
  });

  it('un error de otra parte la abre y la señala', async () => {
    const { html, servidor, turno, boton } = await abrir(REGLAMENTO);
    boton('Guardar')!.click();
    servidor.expectOne((r) => r.method === 'PUT').flush({ status: 400, errores: { 'componentes[0].puntajeMaximo': 'Indica un número mayor que cero.' } }, { status: 400, statusText: '' });
    await turno();
    expect(html.querySelector('[role=tab][aria-selected=true]')!.textContent).toContain('Calificación, con errores');
    expect(html.querySelector('#k-p0-err')!.textContent).toContain('mayor que cero');
  });

  it('antes de activar guarda lo escrito, y no sigue si falta algo', async () => {
    const { html, servidor, turno, boton, escribir } = await abrir(REGLAMENTO);
    await escribir('g-nom', 'Reforma de 2027');
    boton('Activar')!.click();
    servidor.expectOne((r) => r.method === 'PUT').flush({ ...REGLAMENTO, huella: 'h2', pendientes: ['No hay causales de tipo PERDIDA'] });
    await turno();
    expect(html.textContent).toContain('No hay causales de tipo PERDIDA');
    expect(html.querySelector('dialog[open]')).toBeNull();
  });

  it('una versión activada solo se consulta y se puede derogar', async () => {
    const { html, boton } = await abrir({ ...REGLAMENTO, etapa: 'VIGENTE', vigenteDesde: '2026-01-05', resolucion: { organo: 'Consejo Universitario', numero: 'R-1', fecha: '2026-01-02' } });
    expect(html.querySelector<HTMLFieldSetElement>('fieldset.contenido')!.disabled).toBe(true);
    expect(boton('Guardar')).toBeUndefined();
    expect(boton('Derogar')).toBeDefined();
    expect(html.textContent).toContain('Rige desde el 05/01/2026');
  });
});
