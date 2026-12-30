import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import type { PropuestaDeDesignacion } from '../../api/tipos';
import { Designar } from './designar';

const PROPUESTA: PropuestaDeDesignacion = {
  idPostulacion: 90, estudiante: 'María Ríos', asignatura: 'Base de Datos I', convocatoria: 'Convocatoria ordinaria', periodo: '2026-2027 (II)', periodoDesde: '2026-11-03', periodoHasta: '2027-03-19',
  puntaje: 33.6, idModalidad: 1, horasSemanales: 6.5, idDocente: 7, fechaInicio: '2026-12-29', reemplazaA: null, impedimento: null,
  modalidades: [{ id: 1, nombre: 'Docencia', horasMin: 5, horasMax: 10 }, { id: 2, nombre: 'Práctica laboral', horasMin: 5, horasMax: 20 }], docentes: [{ id: 7, nombre: 'Paredes Laura' }],
};

describe('Designar', () => {
  let pantalla: ComponentFixture<Designar>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;
  const turno = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };
  const abrir = async (p: PropuestaDeDesignacion) => {
    pantalla = TestBed.createComponent(Designar);
    pantalla.componentRef.setInput('id', '90');
    pantalla.detectChanges();
    servidor = TestBed.inject(HttpTestingController);
    servidor.expectOne('/api/v1/ayudantias/por-designar/90').flush(p);
    await turno();
  };

  beforeEach(() => TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] }));

  it('propone lo que fijó la convocatoria, muestra el rango de la modalidad y los errores en su campo', async () => {
    const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    await abrir(PROPUESTA);
    const modalidad = html().querySelector<HTMLSelectElement>('#d-mod')!;
    expect(html().textContent).toContain('Entre 5 y 10.');
    modalidad.selectedIndex = 1;
    modalidad.dispatchEvent(new Event('change'));
    await turno();
    expect(html().textContent).toContain('Entre 5 y 20.');
    const boton = html().querySelector<HTMLButtonElement>('.btn-primario')!;
    boton.click();
    const envio = servidor.expectOne('/api/v1/ayudantias');
    expect(envio.request.body).toEqual({ idPostulacion: 90, idModalidad: 2, horasSemanales: 6.5, idDocente: 7, fechaInicio: '2026-12-29', idReemplazaA: null });
    envio.flush({ detail: 'Revisa los campos marcados.', errores: { horasSemanales: 'Escribe las horas semanales.' } }, { status: 400, statusText: '' });
    await turno();
    expect(html().querySelector('.error-campo')!.textContent).toContain('Escribe las horas semanales.');
    boton.click();
    servidor.expectOne('/api/v1/ayudantias').flush({ id: 4, estudiante: 'María Ríos', asignatura: 'Base de Datos I' });
    await turno();
    expect(ir).toHaveBeenCalledWith(['/coordinador/ayudantias', 4], { replaceUrl: true });
  });

  it('el reemplazo indica a quién sustituye y desde cuándo', async () => {
    pantalla = TestBed.createComponent(Designar);
    pantalla.componentRef.setInput('id', '91');
    pantalla.componentRef.setInput('idReemplazada', '4');
    pantalla.detectChanges();
    servidor = TestBed.inject(HttpTestingController);
    servidor.expectOne('/api/v1/ayudantias/4/reemplazos/91').flush({ ...PROPUESTA, idPostulacion: 91, estudiante: 'Carlos Andrade', reemplazaA: 'María Ríos', periodoDesde: '2027-01-06', fechaInicio: '2027-01-06' });
    await turno();
    expect(html().querySelector('h1')!.textContent).toBe('Designar reemplazo');
    expect(html().textContent).toContain('María Ríos, desde el 06/01/2027');
    html().querySelector<HTMLButtonElement>('.btn-primario')!.click();
    expect(servidor.expectOne('/api/v1/ayudantias').request.body).toMatchObject({ idPostulacion: 91, idReemplazaA: 4, fechaInicio: '2027-01-06' });
  });

  it('no permite designar cuando hay un impedimento y dice cuál', async () => {
    await abrir({ ...PROPUESTA, impedimento: 'Ya tiene una ayudantía activa en este período.' });
    expect(html().querySelector('.franja')!.textContent).toContain('Ya tiene una ayudantía activa');
    expect(html().querySelector<HTMLButtonElement>('.btn-primario')!.disabled).toBe(true);
  });
});
