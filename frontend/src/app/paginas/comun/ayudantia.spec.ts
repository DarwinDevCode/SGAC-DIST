import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import type { Ayudantia } from '../../api/tipos';
import { PaginaAyudantia } from './ayudantia';

const AYUDANTIA: Ayudantia = {
  id: 4, estado: 'ACTIVA', estudiante: 'María Ríos', correo: 'maria.rios@uteq.edu.ec', asignatura: 'Base de Datos I', carrera: 'Software', convocatoria: 'Convocatoria ordinaria', periodo: '2026-2027 (II)',
  periodoHasta: '2027-03-19', modalidad: 'Docencia', horasSemanales: 6.5, fechaInicio: '2026-12-29', designadaPor: 'Ing. Jorge Salazar', designadaEn: '2026-12-29T15:00:00Z', docente: 'Ing. Laura Paredes',
  docentes: [{ idDocente: 7, nombre: 'Ing. Laura Paredes', desde: '2026-12-29', hasta: null, motivo: null }], resultadoCorregido: false,
  cambio: { desde: '2099-12-30', hasta: '2100-03-19', docentes: [{ id: 8, nombre: 'Cedeño Rosa' }] },
};

describe('PaginaAyudantia', () => {
  const abrir = async (seccion: string, a: Ayudantia) => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    vi.spyOn(TestBed.inject(Router), 'url', 'get').mockReturnValue(`/${seccion}/ayudantias/4`);
    const pantalla = TestBed.createComponent(PaginaAyudantia);
    pantalla.componentRef.setInput('id', '4');
    pantalla.detectChanges();
    const servidor = TestBed.inject(HttpTestingController);
    servidor.expectOne('/api/v1/ayudantias/4').flush(a);
    const turno = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };
    await turno();
    return { html: pantalla.nativeElement as HTMLElement, servidor, turno };
  };

  it('el coordinador cambia al docente desde la primera fecha posible y ve hasta cuándo estuvo el anterior', async () => {
    const { html, servidor, turno } = await abrir('coordinador', AYUDANTIA);
    const dialogo = [...html.querySelectorAll('dialog')].find((d) => d.querySelector('h2')!.textContent!.includes('docente'))!;
    dialogo.showModal = () => dialogo.setAttribute('open', '');
    dialogo.close = () => dialogo.removeAttribute('open');
    html.querySelector<HTMLButtonElement>('.hoja-cab .btn')!.click();
    await turno();
    dialogo.querySelector<HTMLButtonElement>('.btn-primario')!.click();
    const envio = servidor.expectOne('/api/v1/ayudantias/4/docentes');
    expect(envio.request.body).toEqual({ idDocente: null, desde: '2099-12-30', motivo: '' });
    envio.flush({ ...AYUDANTIA, docentes: [{ ...AYUDANTIA.docentes[0], hasta: '2027-01-11', motivo: 'Licencia' }, { idDocente: 8, nombre: 'Ing. Rosa Cedeño', desde: '2027-01-11', hasta: null, motivo: null }] });
    await turno();
    expect(dialogo.hasAttribute('open')).toBe(false);
    expect(html.querySelector('.lista li')!.textContent).toContain('hasta el 10/01/2027');
  });

  it('el Decano ve los datos y el cierre, sin el seguimiento ni el cambio de docente', async () => {
    const { html } = await abrir('decano', { ...AYUDANTIA, cambio: null });
    expect([...html.querySelectorAll('.pestanas a')].map((x) => x.textContent)).toEqual(['Datos', 'Cierre']);
    expect(html.querySelector('#t-des')).not.toBeNull();
    expect(html.querySelector('.hoja-cab .btn')).toBeNull();
  });

  it('el ayudante ve sus datos sin acciones', async () => {
    const { html } = await abrir('estudiante', { ...AYUDANTIA, cambio: null });
    expect(html.querySelector('h1')!.textContent).toBe('Base de Datos I');
    expect(html.querySelector('.hoja-cab .btn')).toBeNull();
  });
});
