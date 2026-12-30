import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import type { Convocatoria } from '../../api/tipos';
import { ModificarConvocatoria } from './modificar-convocatoria';

const CONVOCATORIA = {
  id: 12, inscripcionHasta: '2027-01-12', oposicionPrevista: '2027-01-25', revision: 4, calendario: [{ nombre: 'Resultados', fecha: '2027-01-29' }],
  ofertas: [{ id: 5, asignatura: 'Estructuras de Datos', cupos: 2, estado: 'ACTIVA' }, { id: 6, asignatura: 'Redes', cupos: 1, estado: 'RETIRADA' }],
} as unknown as Convocatoria;

describe('ModificarConvocatoria', () => {
  let pantalla: ComponentFixture<ModificarConvocatoria>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;
  const guardar = () => html().querySelector<HTMLButtonElement>('.dialogo-pie .btn:last-child')!.click();
  const escribir = (id: string, valor: string) => {
    const e = html().querySelector<HTMLInputElement>(`#${id}`)!;
    e.value = valor;
    e.dispatchEvent(new Event('input'));
  };

  beforeEach(async () => {
    HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    pantalla = TestBed.createComponent(ModificarConvocatoria);
    pantalla.componentRef.setInput('convocatoria', CONVOCATORIA);
    pantalla.detectChanges();
    servidor = TestBed.inject(HttpTestingController);
  });

  it('la prórroga muestra en su campo lo que rechazó el servidor y conserva el diálogo', async () => {
    pantalla.componentInstance.abrir('prorroga');
    await pantalla.whenStable();
    escribir('m-hasta', '2027-01-26');
    escribir('m-motivo', 'Resolución');
    guardar();
    const envio = servidor.expectOne('/api/v1/convocatorias/12/prorroga');
    expect(envio.request.body).toEqual({ inscripcionHasta: '2027-01-26', motivo: 'Resolución' });
    envio.flush({ detail: 'Revisa los datos.', errores: { inscripcionHasta: 'Deja al menos 7 días antes de la oposición.' } }, { status: 400, statusText: 'Bad Request' });
    await pantalla.whenStable();
    await new Promise((r) => setTimeout(r));
    pantalla.detectChanges();
    expect(html().querySelector('#m-hasta-err')!.textContent).toContain('Deja al menos 7 días');
    expect(html().querySelector('dialog')!.hasAttribute('open')).toBe(true);
  });

  it('la corrección envía todos los valores con la revisión que se estaba viendo, sin las asignaturas retiradas', async () => {
    pantalla.componentInstance.abrir('correccion');
    await pantalla.whenStable();
    escribir('m-cupos5', '3');
    escribir('m-motivo', 'Más cupos');
    guardar();
    expect(servidor.expectOne('/api/v1/convocatorias/12/correccion').request.body).toEqual({
      oposicionPrevista: '2027-01-25', cupos: [{ idOferta: 5, cupos: 3 }], calendario: [{ nombre: 'Resultados', fecha: '2027-01-29' }], motivo: 'Más cupos', revision: 4,
    });
  });
});
