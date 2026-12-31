import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import type { Actividad } from '../../api/tipos';
import { PaginaActividad } from './actividad';

const OBSERVADA: Actividad = {
  id: 9, idAyudantia: 4, estudiante: 'María Ríos', asignatura: 'Base de Datos I', fecha: '2027-01-11', horaInicio: '08:00', horaFin: '10:00', horas: 2, idTipoActividad: 1, tipo: 'Acompañamiento tutorial',
  tema: 'Normalización', modalidad: 'PRESENCIAL', descripcion: null, numAsistentes: 12, estado: 'OBSERVADA', observacion: 'Falta la hoja firmada.', revisor: 'Ing. Laura Paredes', revisadaEn: '2027-01-12T15:00:00Z',
  registradaEn: '2027-01-11T16:00:00Z', revision: 3, cierre: null, editable: true, evidencias: [{ id: 21, nombre: 'hoja.pdf', tamano: 2048 }, { id: 22, nombre: 'foto.jpg', tamano: 4096 }],
};

describe('PaginaActividad', () => {
  const abrir = async (seccion: string, entradas: Record<string, string>) => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    vi.spyOn(TestBed.inject(Router), 'url', 'get').mockReturnValue(`/${seccion}/ayudantias/4/actividades/9`);
    const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const pantalla = TestBed.createComponent(PaginaActividad);
    pantalla.componentRef.setInput('idAyudantia', '4');
    Object.entries(entradas).forEach(([k, v]) => pantalla.componentRef.setInput(k, v));
    pantalla.detectChanges();
    const servidor = TestBed.inject(HttpTestingController);
    const turno = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };
    const html = pantalla.nativeElement as HTMLElement;
    const boton = (texto: string) => [...html.querySelectorAll('button')].find((b) => b.textContent!.includes(texto));
    const opciones = () => servidor.expectOne('/api/v1/ayudantias/actividades/opciones').flush({ tipos: [{ id: 1, nombre: 'Acompañamiento tutorial' }], formatos: ['PDF', 'JPG', 'PNG'], maximoMb: 5, maximoEvidencias: 5 });
    return { html, servidor, turno, boton, opciones, ir };
  };
  const datosDe = (cuerpo: FormData) => new Promise((r) => {
    const lector = new FileReader();
    lector.onload = () => r(JSON.parse(lector.result as string));
    lector.readAsText(cuerpo.get('datos') as Blob);
  });

  it('registra la actividad a partir de la planificada', async () => {
    const { html, servidor, turno, boton, opciones, ir } = await abrir('estudiante', { sesion: '2', dia: '2027-01-13' });
    servidor.expectOne('/api/v1/ayudantias/4/planificacion?dia=2027-01-13').flush({ sesiones: [{ id: 2, fecha: '2027-01-13', horaInicio: '08:00', horaFin: '09:30', actividadPrevista: 'Prácticas', lugar: null, registrada: false }] });
    await turno();
    opciones();
    await turno();
    expect(html.querySelector<HTMLInputElement>('#a-tem')!.value).toBe('Prácticas');
    boton('Registrar')!.click();
    const envio = servidor.expectOne('/api/v1/ayudantias/4/actividades');
    expect(await datosDe(envio.request.body)).toMatchObject({ idSesion: 2, fecha: '2027-01-13', horaInicio: '08:00', horaFin: '09:30', idTipoActividad: null });
    envio.flush(OBSERVADA);
    await turno();
    expect(ir).toHaveBeenCalledWith(['/estudiante/ayudantias/4'], { queryParams: { ver: 'planificacion' } });
  });

  it('el ayudante corrige lo observado y conserva solo las evidencias que deja', async () => {
    const { html, servidor, turno, boton, opciones } = await abrir('estudiante', { id: '9' });
    servidor.expectOne('/api/v1/ayudantias/actividades/9').flush(OBSERVADA);
    await turno();
    expect(html.querySelector('.franja')!.textContent).toContain('Falta la hoja firmada.');
    boton('Corregir')!.click();
    await turno();
    opciones();
    await turno();
    html.querySelector<HTMLButtonElement>('[aria-label="Quitar foto.jpg"]')!.click();
    await turno();
    boton('Enviar corrección')!.click();
    const envio = servidor.expectOne('/api/v1/ayudantias/actividades/9');
    expect(await datosDe(envio.request.body)).toMatchObject({ revision: 3, conservar: [21], tema: 'Normalización' });
    envio.flush({ ...OBSERVADA, estado: 'PENDIENTE', revision: 4, evidencias: [OBSERVADA.evidencias[0]] });
    await turno();
    expect(html.querySelectorAll('.lista li').length).toBe(1);
  });

  it('el docente aprueba la que está por validar, sin poder editarla', async () => {
    const { servidor, turno, boton } = await abrir('docente', { id: '9' });
    servidor.expectOne('/api/v1/ayudantias/actividades/9').flush({ ...OBSERVADA, estado: 'PENDIENTE', editable: false });
    await turno();
    expect(boton('Corregir')).toBeUndefined();
    boton('Aprobar')!.click();
    expect(servidor.expectOne('/api/v1/ayudantias/actividades/revision').request.body).toEqual({ actividades: [{ id: 9, revision: 3 }], decision: 'APROBADA', observacion: null });
  });

  it('una actividad aprobada ya no se observa', async () => {
    const { servidor, turno, boton } = await abrir('docente', { id: '9' });
    servidor.expectOne('/api/v1/ayudantias/actividades/9').flush({ ...OBSERVADA, estado: 'APROBADA', observacion: null, editable: false });
    await turno();
    expect(boton('Aprobar')).toBeUndefined();
    expect(boton('Observar')).toBeUndefined();
  });

  it('una observada de un período con el informe aprobado queda cerrada', async () => {
    const { html, servidor, turno, boton } = await abrir('estudiante', { id: '9' });
    servidor.expectOne('/api/v1/ayudantias/actividades/9').flush({ ...OBSERVADA, editable: false, cierre: 'El informe de enero ya está aprobado: esta actividad quedó observada y no se suma.' });
    await turno();
    expect(html.textContent).toContain('El informe de enero ya está aprobado: esta actividad quedó observada y no se suma.');
    expect(boton('Corregir')).toBeUndefined();
  });
});
