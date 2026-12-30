import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import type { CondicionesDeInscripcion, Convocatoria } from '../../api/tipos';
import { Confirmacion } from '../../ui/confirmacion';
import { Postular } from './postular';

const CONVOCATORIA: Convocatoria = {
  id: 40, nombre: 'Ordinaria', tipo: 'ORDINARIA', etapa: 'INSCRIPCION_ABIERTA', idPeriodo: 2, periodo: '2026-2027 (II)', idCarrera: 1, carrera: 'Software',
  inscripcionDesde: '2026-12-28', inscripcionHasta: '2027-01-04', oposicionPrevista: null, publicadaEn: null, calendario: [], modificaciones: [], bases: null, prorrogable: false, revision: 1,
  ofertas: [{ id: 7, idAsignatura: 8, codigo: 'SOF-301', asignatura: 'Estructuras de Datos', docente: 'Ing. Laura Paredes', idModalidad: 3, modalidad: 'Docencia', horasSemanales: 6, cupos: 1, estado: 'ACTIVA' }],
  version: {
    id: 1, nombre: 'Reglamento', diasInscripcion: 5, modalidades: [{ id: 3, nombre: 'Docencia', horasMin: 5, horasMax: 10, practicaLaboral: false }],
    requisitos: [{ id: 1, literal: 'a', descripcion: 'Malla', obligatorio: true, soloPracticaLaboral: false }, { id: 2, literal: 'g', descripcion: 'Prácticas', obligatorio: true, soloPracticaLaboral: true }],
    documentos: [{ id: 5, nombre: 'Horario', obligatorio: true, tamanoMaximoKb: 5120, formatos: ['PDF', 'JPG'] }, { id: 6, nombre: 'Cursos', obligatorio: false, tamanoMaximoKb: 5120, formatos: ['PDF'] }],
  },
};
const CONDICIONES: CondicionesDeInscripcion = { motivo: null, idPostulacion: null, idCarrera: 1, carreras: [{ id: 1, nombre: 'Software' }] };

const leer = (b: Blob) => new Promise<string>((r) => { const l = new FileReader(); l.onload = () => r(l.result as string); l.readAsText(b); });

describe('Postular', () => {
  let pantalla: ComponentFixture<Postular>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;
  const boton = (texto: string) => [...html().querySelectorAll('button')].find((b) => b.textContent!.trim() === texto)!;
  const asentar = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };
  const pulsar = async (texto: string) => { boton(texto).click(); await asentar(); };
  const errores = () => [...html().querySelectorAll('.error-campo')].map((e) => e.textContent!.trim());
  const abrir = async (cambio: Partial<CondicionesDeInscripcion> = {}, idOferta = '7') => {
    pantalla.componentRef.setInput('id', '40');
    pantalla.componentRef.setInput('idOferta', idOferta);
    pantalla.detectChanges();
    servidor.expectOne('/api/v1/convocatorias/40').flush(CONVOCATORIA);
    servidor.expectOne('/api/v1/postulaciones/condiciones?idConvocatoria=40').flush({ ...CONDICIONES, ...cambio });
    await asentar();
  };
  const escribir = (valores: Record<string, string>) => Object.entries(valores).forEach(([id, valor]) => {
    const control = html().querySelector<HTMLInputElement>(`#${id}`)!;
    control.value = valor;
    control.dispatchEvent(new Event('input'));
  });
  const adjuntar = async (id: string, nombre: string) => {
    const control = html().querySelector<HTMLInputElement>(`#${id}`)!;
    Object.defineProperty(control, 'files', { configurable: true, value: [new File(['x'], nombre)] });
    control.dispatchEvent(new Event('change'));
    await asentar();
  };
  const llegarARevision = async () => {
    escribir({ semestre: '6', malla: '62,5', calificacion: '9,35', horas: '8' });
    html().querySelector<HTMLInputElement>('input[type=radio]')!.click();
    await pulsar('Continuar');
    await adjuntar('doc5', 'horario.jpeg');
    await pulsar('Continuar');
  };

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    pantalla = TestBed.createComponent(Postular);
    servidor = TestBed.inject(HttpTestingController);
  });
  afterEach(() => servidor.verify());

  it('no continúa con datos que faltan o están fuera de rango', async () => {
    await abrir();
    escribir({ semestre: '13', malla: '101', calificacion: '9,355' });
    await pulsar('Continuar');
    expect(errores()).toHaveLength(5);
    expect(html().querySelector('[aria-current="step"]')!.textContent).toContain('Datos académicos');
  });

  it('exige los documentos obligatorios y rechaza un formato que el reglamento no admite', async () => {
    await abrir();
    escribir({ semestre: '6', malla: '60', calificacion: '9', horas: '8' });
    html().querySelector<HTMLInputElement>('input[type=radio]')!.click();
    await pulsar('Continuar');
    await adjuntar('doc5', 'horario.docx');
    expect(errores()).toEqual(['El archivo debe ser PDF o JPG.']);
    await adjuntar('doc5', 'horario.pdf');
    expect(errores()).toEqual([]);
    await adjuntar('doc6', 'cursos.pdf');
    html().querySelector<HTMLButtonElement>('[aria-label="Quitar Cursos"]')!.click();
    await pulsar('Continuar');
    expect(html().querySelector('h3 ~ ul')!.textContent).not.toContain('Prácticas');
    expect(html().textContent).not.toContain('cursos.pdf');
  });

  it('envía juntos los datos y los archivos, con el tipo de cada documento', async () => {
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    vi.spyOn(TestBed.inject(Confirmacion), 'pedir').mockResolvedValue(true);
    await abrir();
    await llegarARevision();
    await pulsar('Enviar postulación');
    const envio = servidor.expectOne('/api/v1/postulaciones');
    const cuerpo = envio.request.body as FormData;
    expect(JSON.parse(await leer(cuerpo.get('datos') as Blob))).toEqual({
      idOferta: 7, idCarrera: 1, semestre: 6, porcentajeMalla: 62.5, calificacion: 9.35, horasDisponibles: 8, practicaLaboral: false, documentos: [5],
    });
    expect((cuerpo.getAll('archivos') as File[]).map((a) => a.name)).toEqual(['horario.jpeg']);
    envio.flush({ id: 90 });
    await asentar();
    expect(navegar).toHaveBeenCalledWith(['/estudiante/postulaciones', 90]);
  });

  it('vuelve al paso del campo que rechaza el servidor', async () => {
    vi.spyOn(TestBed.inject(Confirmacion), 'pedir').mockResolvedValue(true);
    await abrir();
    await llegarARevision();
    await pulsar('Enviar postulación');
    servidor.expectOne('/api/v1/postulaciones').flush({ detail: 'Revisa.', errores: { 'documentos[5]': 'El archivo no es un PDF o JPG.' } }, { status: 400, statusText: 'Bad Request' });
    await asentar();
    expect(html().querySelector('[aria-current="step"]')!.textContent).toContain('Documentos');
    expect(errores()).toEqual(['El archivo no es un PDF o JPG.']);
  });

  it('explica por qué no se puede postular y no muestra el formulario', async () => {
    await abrir({ motivo: 'Ya tienes una postulación en esta convocatoria.', idPostulacion: 3 });
    expect(html().querySelector('[role=alert]')!.textContent).toContain('Ya tienes una postulación');
    expect(html().querySelector('form')).toBeNull();
  });

  it('avisa si la asignatura no está en la convocatoria', async () => {
    await abrir({}, '999');
    expect(html().querySelector('h1')!.textContent).toBe('Asignatura no disponible');
  });
});
