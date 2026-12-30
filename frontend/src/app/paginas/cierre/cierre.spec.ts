import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import type { Cierre } from '../../api/tipos';
import { CierreDeAyudantia } from './cierre';

const NADA = { incumplimiento: false, informeFinal: false, terminacion: false, reemplazo: false, certificado: false, desde: '2026-11-03', hasta: '2026-12-30', causales: [] };
const CIERRE: Cierre = {
  incumplimientos: [], umbral: 2, causalDePerdida: false, terminacion: null, informeFinal: null, certificado: null, faltante: 'Falta el informe final del docente.', horas: 12.5, actividadesSinAprobar: 0,
  reemplaza: null, reemplazadaPor: null, acciones: NADA,
};

/** El navegador simulado de las pruebas no tiene Blob.text(). */
const texto = (b: Blob) => new Promise<string>((listo) => { const l = new FileReader(); l.onload = () => listo(l.result as string); l.readAsText(b); });

describe('CierreDeAyudantia', () => {
  const abrir = async (c: Cierre) => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
    const pantalla = TestBed.createComponent(CierreDeAyudantia);
    pantalla.componentRef.setInput('ayudantia', 4);
    pantalla.detectChanges();
    const servidor = TestBed.inject(HttpTestingController);
    servidor.expectOne('/api/v1/ayudantias/4/cierre').flush(c);
    const turno = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };
    await turno();
    const html = pantalla.nativeElement as HTMLElement;
    const pulsar = async (texto: string) => { [...html.querySelectorAll<HTMLButtonElement>('button')].filter((b) => b.textContent!.trim() === texto && !b.closest('dialog:not([open])')).at(-1)!.click(); await turno(); };
    return { html, servidor, turno, pulsar };
  };

  it('sin acciones solo informa lo que falta', async () => {
    const { html } = await abrir(CIERRE);
    expect(html.textContent).toContain('Falta el informe final del docente.');
    expect(html.querySelectorAll('section button').length).toBe(0);
  });

  it('la pérdida pide la resolución y advierte la inhabilitación; los errores aparecen en su campo', async () => {
    const { html, servidor, turno, pulsar } = await abrir({ ...CIERRE, causalDePerdida: true, acciones: { ...NADA, terminacion: true, causales: [{ id: 3, tipo: 'PERDIDA', descripcion: 'Incumplimiento' }, { id: 5, tipo: 'FINALIZACION', descripcion: 'Renuncia' }] } });
    expect(html.textContent).toContain('es causal de pérdida');
    await pulsar('Registrar terminación');
    const causa = html.querySelector<HTMLSelectElement>('#t-cau')!;
    causa.selectedIndex = 1;
    causa.dispatchEvent(new Event('change'));
    await turno();
    expect(html.querySelector('dialog[open]')!.textContent).toContain('quedará inhabilitado');
    await pulsar('Terminar ayudantía');
    const envio = servidor.expectOne('/api/v1/ayudantias/4/terminacion');
    const datos = JSON.parse(await texto((envio.request.body as FormData).get('datos') as Blob));
    expect(datos).toEqual({ idCausal: 3, fecha: null, detalle: '', resolucion: null });
    envio.flush({ detail: 'Revisa los campos marcados.', errores: { 'resolucion.numero': 'Escribe el número de la resolución.' } }, { status: 400, statusText: '' });
    await turno();
    expect(html.querySelector('dialog[open] .error-campo')!.textContent).toContain('Escribe el número');
  });

  it('el docente valora el rendimiento sin una opción marcada de antemano', async () => {
    const { html, servidor, turno, pulsar } = await abrir({ ...CIERRE, acciones: { ...NADA, informeFinal: true } });
    await pulsar('Registrar');
    const opciones = html.querySelectorAll<HTMLInputElement>('dialog[open] input[type=radio]');
    expect([...opciones].some((o) => o.checked)).toBe(false);
    opciones[1].click();
    await pulsar('Guardar informe');
    const envio = servidor.expectOne('/api/v1/ayudantias/4/informe-final');
    expect(envio.request.body).toEqual({ favorable: false, comentario: '' });
    envio.flush({ ...CIERRE, informeFinal: { favorable: false, comentario: 'Faltó', docente: 'Ing. Laura Paredes', registradoEn: '2026-12-30T15:00:00Z' }, faltante: 'El informe final del docente no fue favorable.' });
    await turno();
    expect(html.textContent).toContain('Rendimiento no favorable');
  });

  it('la primera descarga emite el certificado y avisa las horas que no contarán', async () => {
    const autorizado = { autorizadoPor: 'Ing. Alonso Murillo', autorizadoEn: '2026-12-30T15:00:00Z', resolucion: null, emitidoEn: null, codigo: null, horas: null };
    const c = { ...CIERRE, certificado: autorizado, faltante: null, actividadesSinAprobar: 2, acciones: { ...NADA, certificado: true } };
    const { html, servidor, turno, pulsar } = await abrir(c);
    expect(html.querySelector('.franja')!.textContent).toContain('2 actividades no están aprobadas');
    await pulsar('Descargar certificado');
    servidor.expectOne((r) => r.method === 'POST' && r.url === '/api/v1/ayudantias/4/certificado').flush({ ...c, certificado: { ...autorizado, emitidoEn: '2026-12-30T16:00:00Z', codigo: 'ABCD234567', horas: 12.5 } });
    servidor.expectOne((r) => r.method === 'GET' && r.url === '/api/v1/ayudantias/4/certificado').flush(null, { status: 503, statusText: '' });
    await turno();
    expect(html.textContent).toContain('ABCD234567');
    expect(html.querySelector('.franja')).toBeNull();
    expect(html.querySelector<HTMLButtonElement>('.btn-primario')!.disabled).toBe(false);
  });
});
