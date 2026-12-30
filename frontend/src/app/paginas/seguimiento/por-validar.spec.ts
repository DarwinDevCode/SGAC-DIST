import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { PorValidar } from './por-validar';

const actividad = (id: number) => ({ id, idAyudantia: 4, estudiante: 'María Ríos', asignatura: 'Base de Datos I', fecha: '2027-01-11', horaInicio: '08:00', horaFin: '10:00', horas: 2, tipo: 'Tutoría', tema: `Tema ${id}`, estado: 'PENDIENTE', evidencias: 1, revision: id * 10 });
const LISTA = '/api/v1/ayudantias/actividades?estado=PENDIENTE';

describe('PorValidar', () => {
  it('aprueba solo las elegidas y vuelve a pedir la lista', async () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    const pantalla = TestBed.createComponent(PorValidar);
    pantalla.detectChanges();
    const servidor = TestBed.inject(HttpTestingController);
    const turno = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };
    servidor.expectOne((p) => p.urlWithParams.startsWith(LISTA)).flush({ contenido: [actividad(1), actividad(2), actividad(3)], total: 3, pagina: 0, tamano: 20 });
    await turno();
    const html = pantalla.nativeElement as HTMLElement;
    const aprobar = html.querySelector<HTMLButtonElement>('.hoja-cab .btn')!;
    expect(aprobar.disabled).toBe(true);
    const casillas = html.querySelectorAll<HTMLInputElement>('input[type=checkbox]');
    casillas[0].click();
    await turno();
    casillas[2].click();
    await turno();
    expect(aprobar.textContent).toContain('Aprobar 2');
    aprobar.click();
    const envio = servidor.expectOne('/api/v1/ayudantias/actividades/revision');
    expect(envio.request.body).toEqual({ actividades: [{ id: 1, revision: 10 }, { id: 3, revision: 30 }], decision: 'APROBADA', observacion: null });
    envio.flush(null, { status: 204, statusText: 'x' });
    await turno();
    servidor.expectOne((p) => p.urlWithParams.startsWith(LISTA)).flush({ contenido: [actividad(2)], total: 1, pagina: 0, tamano: 20 });
    await turno();
    expect(html.querySelectorAll('tbody tr').length).toBe(1);
    expect(html.querySelector<HTMLButtonElement>('.hoja-cab .btn')!.disabled).toBe(true);
  });
});
