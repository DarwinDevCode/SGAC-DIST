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
  aval: null,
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
  const guardar = () => html().querySelector<HTMLButtonElement>('.pie .btn-primario')!;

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
