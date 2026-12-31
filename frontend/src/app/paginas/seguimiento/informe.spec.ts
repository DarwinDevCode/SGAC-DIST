import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import type { Informe } from '../../api/tipos';
import { Confirmacion } from '../../ui/confirmacion';
import { PaginaInforme } from './informe';

const INFORME: Informe = {
  id: 12, idAyudantia: 4, estudiante: 'María Ríos', asignatura: 'Base de Datos I', desde: '2027-01-01', hasta: '2027-01-31', resumen: 'Se dieron tutorías.', estado: 'ENVIADO', observacion: null, revisor: null, revisadoEn: null,
  enviadoEn: '2027-02-01T15:00:00Z', horas: 2, sinAprobar: 1, observadas: 0, revision: 0, editable: false,
  actividades: [{ id: 9, idAyudantia: 4, estudiante: 'María Ríos', asignatura: 'Base de Datos I', fecha: '2027-01-11', horaInicio: '08:00', horaFin: '10:00', horas: 2, tipo: 'Tutoría', tema: 'Normalización', modalidad: 'PRESENCIAL', estado: 'APROBADA', evidencias: 1, revision: 1 }],
};

describe('PaginaInforme', () => {
  const abrir = async (seccion: string, entradas: Record<string, string>) => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    vi.spyOn(TestBed.inject(Router), 'url', 'get').mockReturnValue(`/${seccion}/ayudantias/4/informes/12`);
    const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const pantalla = TestBed.createComponent(PaginaInforme);
    pantalla.componentRef.setInput('idAyudantia', '4');
    Object.entries(entradas).forEach(([k, v]) => pantalla.componentRef.setInput(k, v));
    pantalla.detectChanges();
    const servidor = TestBed.inject(HttpTestingController);
    const turno = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };
    const html = pantalla.nativeElement as HTMLElement;
    const boton = (texto: string) => [...html.querySelectorAll('button')].find((b) => b.textContent!.includes(texto));
    return { html, servidor, turno, boton, ir };
  };

  it('el ayudante escribe el del período terminado y pasa a verlo', async () => {
    const { html, servidor, turno, boton, ir } = await abrir('estudiante', { desde: '2027-01-01' });
    servidor.expectOne('/api/v1/ayudantias/4/informes').flush({ activa: true, periodos: [{ desde: '2027-01-01', hasta: '2027-01-31', terminado: true, aprobadas: 1, horas: 2, sinAprobar: 1, idInforme: null, estado: null }] });
    await turno();
    expect(html.querySelector('.franja')!.textContent).toContain('Falta 1 actividad por validar');
    const resumen = html.querySelector<HTMLTextAreaElement>('#i-res')!;
    resumen.value = 'Se dieron tutorías.';
    resumen.dispatchEvent(new Event('input'));
    boton('Enviar al docente')!.click();
    const envio = servidor.expectOne('/api/v1/ayudantias/4/informes');
    expect(envio.request.body).toEqual({ desde: '2027-01-01', resumen: 'Se dieron tutorías.' });
    envio.flush(INFORME);
    await turno();
    expect(ir).toHaveBeenCalledWith(['/estudiante/ayudantias/4', 'informes', 12], { replaceUrl: true });
  });

  it('el docente lo observa con su motivo', async () => {
    const { html, servidor, turno, boton } = await abrir('docente', { id: '12' });
    servidor.expectOne('/api/v1/ayudantias/informes/12').flush(INFORME);
    await turno();
    const dialogo = html.querySelector('dialog')!;
    dialogo.showModal = () => dialogo.setAttribute('open', '');
    dialogo.close = () => dialogo.removeAttribute('open');
    boton('Observar')!.click();
    await turno();
    const texto = html.querySelector<HTMLTextAreaElement>('#o-texto')!;
    texto.value = 'Agrega las novedades.';
    texto.dispatchEvent(new Event('input'));
    dialogo.querySelector<HTMLButtonElement>('.btn-primario')!.click();
    const envio = servidor.expectOne('/api/v1/ayudantias/informes/12/revision');
    expect(envio.request.body).toEqual({ decision: 'OBSERVADO', observacion: 'Agrega las novedades.', observadas: null, revision: 0 });
    envio.flush({ ...INFORME, estado: 'OBSERVADO', observacion: 'Agrega las novedades.', revision: 1 });
    await turno();
    expect(html.querySelector('dialog')).toBeNull();
    expect(html.querySelector('.franja')!.textContent).toContain('Agrega las novedades.');
  });

  it('el docente ve por qué no puede aprobarlo y, una vez aprobado, ya no puede cambiarlo', async () => {
    const { html, servidor, turno, boton } = await abrir('docente', { id: '12' });
    servidor.expectOne('/api/v1/ayudantias/informes/12').flush(INFORME);
    await turno();
    boton('Aprobar informe')!.click();
    servidor.expectOne('/api/v1/ayudantias/informes/12/revision').flush({ status: 409, detail: 'Valida primero la actividad pendiente de este período.' }, { status: 409, statusText: 'Conflict' });
    await turno();
    servidor.expectOne('/api/v1/ayudantias/informes/12').flush({ ...INFORME, sinAprobar: 0 });
    await turno();
    expect(html.textContent).toContain('Valida primero la actividad pendiente de este período.');
    boton('Aprobar informe')!.click();
    servidor.expectOne('/api/v1/ayudantias/informes/12/revision').flush({ ...INFORME, estado: 'APROBADO', sinAprobar: 0, revision: 1 });
    await turno();
    expect(boton('Aprobar informe')).toBeUndefined();
    expect(boton('Observar')).toBeUndefined();
  });

  it('si hay observadas, el docente confirma que no se sumarán', async () => {
    const { servidor, turno, boton } = await abrir('docente', { id: '12' });
    servidor.expectOne('/api/v1/ayudantias/informes/12').flush({ ...INFORME, sinAprobar: 2, observadas: 2 });
    await turno();
    const pedir = vi.spyOn(TestBed.inject(Confirmacion), 'pedir').mockResolvedValueOnce(false).mockResolvedValueOnce(true);
    boton('Aprobar informe')!.click();
    await turno();
    expect(pedir.mock.calls[0][0].mensaje).toBe('Hay 2 actividades observadas en este período. Si apruebas ahora, no se sumarán.');
    servidor.expectNone('/api/v1/ayudantias/informes/12/revision');
    boton('Aprobar informe')!.click();
    await turno();
    const envio = servidor.expectOne('/api/v1/ayudantias/informes/12/revision');
    expect(envio.request.body).toEqual({ decision: 'APROBADO', observacion: null, observadas: 2, revision: 0 });
    envio.flush({ ...INFORME, estado: 'APROBADO', sinAprobar: 2, observadas: 2, revision: 1 });
    await turno();
    expect(boton('Aprobar informe')).toBeUndefined();
  });
});
