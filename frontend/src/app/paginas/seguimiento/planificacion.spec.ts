import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import type { SemanaPlanificada } from '../../api/tipos';
import { PlanificacionSemanal } from './planificacion';

const SEMANA: SemanaPlanificada = {
  semana: '2027-01-11', desde: '2027-01-11', hasta: '2027-01-17', primera: '2027-01-04', ultima: '2027-03-15', horasSemanales: 6.5, editable: true,
  sesiones: [
    { id: 1, fecha: '2027-01-11', horaInicio: '08:00', horaFin: '10:00', actividadPrevista: 'Tutoría', lugar: 'Aula 3', registrada: true },
    { id: 2, fecha: '2027-01-13', horaInicio: '08:00', horaFin: '09:30', actividadPrevista: 'Prácticas', lugar: null, registrada: false },
  ],
};
const RUTA = '/api/v1/ayudantias/4/planificacion';

describe('PlanificacionSemanal', () => {
  const abrir = async (seccion: string, semana: SemanaPlanificada) => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    vi.spyOn(TestBed.inject(Router), 'url', 'get').mockReturnValue(`/${seccion}/ayudantias/4`);
    const pantalla = TestBed.createComponent(PlanificacionSemanal);
    pantalla.componentRef.setInput('ayudantia', 4);
    pantalla.detectChanges();
    const servidor = TestBed.inject(HttpTestingController);
    servidor.expectOne(RUTA).flush(semana);
    const turno = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };
    await turno();
    const html = pantalla.nativeElement as HTMLElement;
    const boton = (texto: string) => [...html.querySelectorAll('button')].find((b) => b.textContent!.includes(texto));
    return { html, servidor, turno, boton };
  };

  it('envía la semana completa sin las ya registradas y ubica el error en su fila', async () => {
    const { html, servidor, turno, boton } = await abrir('estudiante', SEMANA);
    boton('Cambiar planificación')!.click();
    await turno();
    expect(html.querySelectorAll('.sesion').length).toBe(1);
    const fin = html.querySelector<HTMLInputElement>('#fin-0')!;
    fin.value = '13:30';
    fin.dispatchEvent(new Event('input'));
    await turno();
    expect(html.querySelector('.excede')!.textContent).toContain('7.5 de 6.5 horas');
    boton('Guardar semana')!.click();
    const envio = servidor.expectOne(`${RUTA}/2027-01-11`);
    expect(envio.request.body).toEqual([{ fecha: '2027-01-13', horaInicio: '08:00', horaFin: '13:30', actividadPrevista: 'Prácticas', lugar: null }]);
    envio.flush({ detail: 'Revisa los datos.', errores: { 'sesiones[0].horaInicio': 'Se cruza.' } }, { status: 422, statusText: 'x' });
    await turno();
    expect(html.querySelector('#ini-0-err')!.textContent).toBe('Se cruza.');
  });

  it('copia la semana anterior con sus fechas corridas', async () => {
    const { html, servidor, turno, boton } = await abrir('estudiante', { ...SEMANA, sesiones: [] });
    boton('Planificar semana')!.click();
    await turno();
    html.querySelector<HTMLButtonElement>('.quitar')!.click();
    await turno();
    boton('Copiar la semana anterior')!.click();
    servidor.expectOne(`${RUTA}?dia=2027-01-04`).flush({ ...SEMANA, sesiones: [{ ...SEMANA.sesiones[1], fecha: '2027-01-06' }] });
    await turno();
    expect(html.querySelector<HTMLSelectElement>('#dia-0')!.value).toBe('2027-01-13');
    expect(html.querySelector<HTMLInputElement>('#act-0')!.value).toBe('Prácticas');
  });

  it('el docente solo la consulta', async () => {
    const { html, boton } = await abrir('docente', SEMANA);
    expect(html.querySelectorAll('.lista li').length).toBe(2);
    expect(boton('Cambiar planificación')).toBeUndefined();
  });
});
