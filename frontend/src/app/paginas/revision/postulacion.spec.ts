import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import type { RevisionDePostulacion } from '../../api/tipos';
import type { CodigoRol } from '../../sesion/roles';
import { Sesion } from '../../sesion/sesion';
import { RevisionPostulacion } from './postulacion';

const RUTA = '/api/v1/revision/postulaciones/90';
const POSTULACION: RevisionDePostulacion = {
  id: 90, estado: 'ENVIADA', motivoEstado: null, enviadaEn: '2026-12-29T03:30:00Z', estudiante: 'Carlos Andrade', correo: 'c@uteq.edu.ec', convocatoria: 'Ordinaria',
  inscripcionHasta: '2027-01-05', asignatura: 'Base de Datos I', docente: null,
  declarados: { carrera: 'Software', semestre: 6, porcentajeMalla: 62.5, calificacion: 9.35, horasDisponibles: 8, practicaLaboral: false },
  aval: null, faltaParaAdmitir: ['No hay aval favorable del docente'],
  requisitos: [{ id: 6, literal: 'f', descripcion: 'Contar con el aval', obligatorio: true, aplica: true, esAval: true, documentos: [], resultado: null, observacion: null, idDocumento: null, verificador: null, verificadoEn: null }],
  correccion: null, correcciones: [],
  documentos: [
    { id: 3, tipo: 'Horario de clases', nombre: 'horario.pdf', tamano: 2048, estado: 'PENDIENTE', observacion: null, revisor: null, revisadoEn: null },
    { id: 4, tipo: 'Récord académico', nombre: 'record.pdf', tamano: 2048, estado: 'APROBADO', observacion: null, revisor: 'Ing. Jorge Salazar', revisadoEn: '2026-12-29T03:30:00Z' },
  ],
};

describe('RevisionPostulacion', () => {
  let pantalla: ComponentFixture<RevisionPostulacion>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;
  const abrir = async (rol: CodigoRol) => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), { provide: Sesion, useValue: { rol: signal({ rol }) } }],
    });
    pantalla = TestBed.createComponent(RevisionPostulacion);
    pantalla.componentRef.setInput('id', '90');
    pantalla.detectChanges();
    servidor = TestBed.inject(HttpTestingController);
    servidor.expectOne(RUTA).flush(POSTULACION);
    await pantalla.whenStable();
  };
  const turno = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };
  const guardar = () => html().querySelector<HTMLButtonElement>('app-documentos-revision .pie .btn-primario')!;

  it('el coordinador observa un documento: exige el texto y envía solo lo que cambió', async () => {
    await abrir('COORDINADOR');
    expect(guardar().disabled).toBe(true);
    html().querySelector<HTMLInputElement>('input[name=doc-3][value=OBSERVADO]')!.click();
    await turno();
    guardar().click();
    await turno();
    expect(html().querySelector('.error-campo')!.textContent).toContain('Escribe qué debe corregir.');
    const texto = html().querySelector<HTMLTextAreaElement>('#obs-3')!;
    texto.value = 'No se lee la firma.';
    texto.dispatchEvent(new Event('input'));
    await turno();
    guardar().click();
    const envio = servidor.expectOne(`${RUTA}/documentos`);
    expect(envio.request.body).toEqual([{ id: 3, estado: 'OBSERVADO', observacion: 'No se lee la firma.' }]);
    envio.flush({ ...POSTULACION, documentos: [{ ...POSTULACION.documentos[0], estado: 'OBSERVADO', observacion: 'No se lee la firma.' }] });
    await turno();
    expect(html().querySelector('.lista')!.textContent).toContain('Observado');
    expect(guardar().disabled).toBe(true);
  });

  it('sin aval favorable no se puede marcar ese requisito ni admitir, y se dice qué falta', async () => {
    await abrir('COORDINADOR');
    expect(html().querySelectorAll<HTMLInputElement>('app-admision input[type=radio]')[1].disabled).toBe(true);
    expect(html().querySelector<HTMLButtonElement>('app-admision .seccion .btn-primario')!.disabled).toBe(true);
    expect(html().querySelector('.falta')!.textContent).toContain('No hay aval favorable');
  });

  it('verifica el requisito y después admite', async () => {
    await abrir('COORDINADOR');
    const aval = { favorable: true, observacion: null, docente: 'Ing. Laura Paredes', registradoEn: '2026-12-29T03:30:00Z' };
    pantalla.componentInstance['consulta'].datos.set({ ...POSTULACION, aval, faltaParaAdmitir: [] });
    await turno();
    const admitir = () => html().querySelector<HTMLButtonElement>('app-admision .seccion .btn-primario')!;
    html().querySelectorAll<HTMLInputElement>('app-admision input[type=radio]')[1].click();
    await turno();
    expect(admitir().disabled).toBe(true);
    html().querySelector<HTMLButtonElement>('app-admision .pie .btn')!.click();
    const envio = servidor.expectOne(`${RUTA}/requisitos`);
    expect(envio.request.body).toEqual([{ id: 6, resultado: 'CUMPLE', observacion: '', idDocumento: null }]);
    envio.flush({ ...POSTULACION, aval, faltaParaAdmitir: [], requisitos: [{ ...POSTULACION.requisitos[0], resultado: 'CUMPLE' }] });
    await turno();
    const dialogo = html().querySelector<HTMLDialogElement>('app-admision dialog')!;
    dialogo.showModal = () => dialogo.setAttribute('open', '');
    dialogo.close = () => dialogo.removeAttribute('open');
    admitir().click();
    await turno();
    dialogo.querySelector<HTMLButtonElement>('.btn-primario')!.click();
    const decision = servidor.expectOne(`${RUTA}/admision`);
    expect(decision.request.body).toEqual({ admitida: true, motivo: null });
    decision.flush({ ...POSTULACION, estado: 'ADMITIDA' });
    await turno();
    expect(html().querySelector('.titulo-estado')!.textContent).toContain('Admitida');
    expect(html().querySelector('app-admision .pie')).toBeNull();
  });

  it('corrige una admisión cerrada: exige el motivo y la resolución, y muestra a quiénes les cambia el resultado', async () => {
    await abrir('COORDINADOR');
    const requisito = { ...POSTULACION.requisitos[0], esAval: false, resultado: 'CUMPLE' as const };
    pantalla.componentInstance['consulta'].datos.set({ ...POSTULACION, estado: 'GANADORA', requisitos: [requisito], correccion: { admision: true, enOrdenDeMerito: true, resultadosPublicados: true } });
    await turno();
    html().querySelector<HTMLButtonElement>('app-admision .hoja-cab .btn')!.click();
    await turno();
    expect(html().querySelectorAll('.lista .opcion')).toHaveLength(2);
    html().querySelectorAll<HTMLInputElement>('app-admision .lista input[type=radio]')[1].click();
    html().querySelectorAll<HTMLInputElement>('input[name=queda]')[1].click();
    await turno();
    const enviar = () => html().querySelector<HTMLButtonElement>('app-admision form .btn-primario')!.click();
    enviar();
    await turno();
    expect([...html().querySelectorAll('app-admision form .error-campo')].map((e) => e.textContent)).toHaveLength(3);
    const escribir = (id: string, valor: string) => { const e = html().querySelector<HTMLInputElement>(`#${id}`)!; e.value = valor; e.dispatchEvent(new Event('input')); };
    escribir('motivo-corr', 'Se revisó otro récord.');
    escribir('res-num', '12');
    escribir('res-fec', '2027-01-20');
    for (const d of html().querySelectorAll('dialog')) { d.showModal = () => d.setAttribute('open', ''); d.close = () => d.removeAttribute('open'); }
    await turno();
    enviar();
    const previa = servidor.expectOne(`${RUTA}/correcciones/previa`);
    expect(previa.request.body).toEqual({ requisitos: [{ id: 6, resultado: 'NO_CUMPLE', observacion: '', idDocumento: null }], admitida: false, motivo: 'Se revisó otro récord.',
      resolucion: { organo: 'Consejo Directivo', numero: '12', fecha: '2027-01-20' } });
    previa.flush([{ idPostulacion: 90, estudiante: 'Carlos Andrade', antes: 'Puesto 1, 30 puntos, ganador', ahora: null }, { idPostulacion: 91, estudiante: 'María Ríos', antes: 'Puesto 2, 28 puntos, no ganador', ahora: 'Puesto 1, 28 puntos, ganador' }]);
    await turno();
    expect(html().querySelector('.efectos')!.textContent).toContain('Ahora: Puesto 1, 28 puntos, ganador');
    html().querySelector<HTMLButtonElement>('dialog[open] .btn-peligro')!.click();
    servidor.expectOne(`${RUTA}/correcciones`).flush({ ...POSTULACION, estado: 'NO_ADMITIDA', requisitos: [requisito], correccion: { admision: false, enOrdenDeMerito: false, resultadosPublicados: true } });
    await turno();
    expect(html().querySelector('app-admision form')).toBeNull();
    expect(html().querySelector('.titulo-estado')!.textContent).toContain('No admitida');
  });

  it('el docente registra su aval después de elegir una decisión', async () => {
    await abrir('DOCENTE');
    const boton = () => html().querySelector<HTMLButtonElement>('app-aval .btn-primario')!;
    boton().click();
    await turno();
    expect(html().querySelector('app-aval .error-campo')!.textContent).toBe('Elige una decisión.');
    html().querySelectorAll<HTMLInputElement>('app-aval input[type=radio]')[1].click();
    await turno();
    boton().click();
    const envio = servidor.expectOne(`${RUTA}/aval`);
    expect(envio.request.body).toEqual({ favorable: false, observacion: '' });
    envio.flush({ ...POSTULACION, aval: { favorable: false, observacion: null, docente: 'Ing. Laura Paredes', registradoEn: '2026-12-29T03:30:00Z' } });
    await turno();
    expect(html().querySelector('app-aval')!.textContent).toContain('No favorable');
  });

  it('el docente consulta los documentos y no puede revisarlos', async () => {
    await abrir('DOCENTE');
    expect(html().querySelectorAll('.lista > li')).toHaveLength(2);
    expect(html().querySelector('app-documentos-revision input[type=radio]')).toBeNull();
    expect(guardar()).toBeNull();
  });
});
