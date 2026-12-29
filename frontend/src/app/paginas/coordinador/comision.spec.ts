import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { PaginaComision } from './comision';

const VACIA = {
  idConvocatoria: 12, convocatoria: 'Ordinaria', cargos: [{ id: 1, nombre: 'Presidente', descripcion: 'Decano', cantidad: 1 }, { id: 2, nombre: 'Vocal', descripcion: 'Docente', cantidad: 2 }],
  resolucion: null, integrantes: [], faltantes: ['La comisión tiene 0 de 1 en el cargo Presidente'], corregible: true, reemplazable: false, candidatos: [{ id: 7, nombre: 'Paredes Laura' }, { id: 8, nombre: 'Bravo Irene' }],
};
const REGISTRADA = {
  ...VACIA, corregible: false, reemplazable: true, faltantes: [], resolucion: { organo: 'Consejo Directivo', numero: 'R-1', fecha: '2027-01-04' },
  integrantes: [
    { id: 30, idCargo: 1, idUsuario: 9, nombre: 'Murillo Alonso', desde: '2027-01-05T10:00:00-05:00', hasta: '2027-01-06T10:00:00-05:00', motivoReemplazo: 'Excusa', documentoReemplazo: 'Memo 3' },
    { id: 31, idCargo: 1, idUsuario: 7, nombre: 'Paredes Laura', desde: '2027-01-06T10:00:00-05:00', hasta: null, motivoReemplazo: null, documentoReemplazo: null },
  ],
};

describe('PaginaComision', () => {
  let pantalla: ComponentFixture<PaginaComision>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;
  const abrir = async (datos: object) => {
    pantalla.detectChanges();
    servidor.expectOne('/api/v1/convocatorias/12/comision').flush(datos);
    await pantalla.whenStable();
    pantalla.detectChanges();
    await pantalla.whenStable();
  };

  beforeEach(() => {
    HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])] });
    pantalla = TestBed.createComponent(PaginaComision);
    pantalla.componentRef.setInput('id', '12');
    servidor = TestBed.inject(HttpTestingController);
  });

  it('pide un puesto por cada persona de la composición y marca el que rechazó el servidor', async () => {
    await abrir(VACIA);
    const puestos = [...html().querySelectorAll('select')];
    expect(puestos.length).toBe(3);
    puestos[2].selectedIndex = 1;
    puestos[2].dispatchEvent(new Event('change'));
    html().querySelector('form')!.dispatchEvent(new Event('submit'));
    const envio = servidor.expectOne({ method: 'PUT', url: '/api/v1/convocatorias/12/comision' });
    expect(envio.request.body).toEqual({ resolucion: { organo: 'Consejo Directivo', numero: '', fecha: null }, integrantes: [{ idCargo: 2, idUsuario: 7 }] });
    envio.flush({ detail: 'Revisa', errores: { 'integrantes[0]': 'Esta persona ya está en otro cargo.' } }, { status: 400, statusText: 'Bad Request' });
    await new Promise((r) => setTimeout(r));
    pantalla.detectChanges();
    expect(html().querySelector('#c-p2-err')!.textContent).toContain('ya está en otro cargo');
  });

  it('después de calificar solo se reemplaza, y el reemplazo queda a la vista', async () => {
    await abrir(REGISTRADA);
    expect(html().querySelector('form')).toBeNull();
    expect(html().textContent).toContain('Memo 3');
    html().querySelector<HTMLButtonElement>('.integrantes button')!.click();
    pantalla.detectChanges();
    await pantalla.whenStable();
    const quien = html().querySelector<HTMLSelectElement>('#r-quien')!;
    expect([...quien.options].map((o) => o.text)).toEqual(['Elige a una persona', 'Bravo Irene']);
  });
});
