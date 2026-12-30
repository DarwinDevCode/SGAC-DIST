import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import type { Convocatoria, OpcionesConvocatoria } from '../../api/tipos';
import { Confirmacion } from '../../ui/confirmacion';
import { ConvocatoriaEditor } from './convocatoria-editor';

const VERSION = { id: 1, nombre: 'Reglamento', diasInscripcion: 5, requisitos: [], documentos: [], modalidades: [{ id: 3, nombre: 'Docencia', horasMin: 5, horasMax: 10, practicaLaboral: false }] };
const OPCIONES: OpcionesConvocatoria = {
  version: VERSION, periodos: [{ id: 2, nombre: '2026-2027 (II)', vigente: true }],
  asignaturas: [
    { id: 8, codigo: 'SOF-301', nombre: 'Estructuras de Datos', responsables: [{ idPeriodo: 2, docente: 'Ing. Laura Paredes' }] },
    { id: 9, codigo: 'SOF-302', nombre: 'Base de Datos I', responsables: [] },
  ],
};
const GUARDADA: Convocatoria = {
  id: 40, nombre: 'Convocatoria ordinaria 2026-2027 (II)', tipo: 'ORDINARIA', etapa: 'BORRADOR', idPeriodo: 2, periodo: '2026-2027 (II)', idCarrera: 1, carrera: 'Software',
  inscripcionDesde: null, inscripcionHasta: null, oposicionPrevista: null, publicadaEn: null, version: VERSION, ofertas: [], calendario: [], modificaciones: [], bases: null, prorrogable: false, revision: 1,
};
const API = '/api/v1/convocatorias';

describe('ConvocatoriaEditor', () => {
  let pantalla: ComponentFixture<ConvocatoriaEditor>;
  let servidor: HttpTestingController;
  let navegar: ReturnType<typeof vi.spyOn>;
  const html = (): HTMLElement => pantalla.nativeElement;
  const boton = (texto: string) => [...html().querySelectorAll('button')].find((b) => b.textContent!.trim() === texto)!;
  const asentar = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };
  const poner = async (selector: string, valor: string, evento = 'input') => {
    const control = html().querySelector<HTMLInputElement>(selector)!;
    control.value = valor;
    control.dispatchEvent(new Event(evento));
    await asentar();
  };
  const elegirBases = async (nombre: string, contenido = '%PDF-1.7') => {
    const control = html().querySelector<HTMLInputElement>('#bases')!;
    Object.defineProperty(control, 'files', { configurable: true, value: [new File([contenido], nombre)] });
    control.dispatchEvent(new Event('change'));
    await asentar();
  };

  beforeEach(async () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    pantalla = TestBed.createComponent(ConvocatoriaEditor);
    pantalla.detectChanges();
    servidor = TestBed.inject(HttpTestingController);
    servidor.expectOne(`${API}/opciones`).flush(OPCIONES);
    await asentar();
  });
  afterEach(() => servidor.verify());

  it('muestra junto a cada campo todo lo que falta para publicar, y quita el mensaje al corregirlo', async () => {
    boton('Agregar asignatura').click();
    await asentar();
    boton('Publicar convocatoria').click();
    servidor.expectOne(`${API}/comprobacion?conBases=false`).flush(
      { detail: 'Revisa los datos.', errores: { tipo: 'Elige el tipo.', 'ofertas[0].idAsignatura': 'Elige la asignatura.', bases: 'Adjunta las bases del concurso.' } }, { status: 400, statusText: 'Bad Request' });
    await asentar();
    expect([...html().querySelectorAll('.error-campo')].map((e) => e.textContent)).toEqual(['Elige el tipo.', 'Elige la asignatura.', 'Adjunta las bases del concurso.']);
    await poner('#tipo', 'ORDINARIA', 'change');
    expect(html().querySelector('#tipo-err')).toBeNull();
  });

  it('indica el docente responsable de la asignatura en el período elegido', async () => {
    boton('Agregar asignatura').click();
    await asentar();
    const asignatura = html().querySelector<HTMLSelectElement>('#asig0')!;
    asignatura.selectedIndex = 1;
    asignatura.dispatchEvent(new Event('change'));
    await asentar();
    expect(html().querySelector('#asig0-ay')!.textContent).toBe('Docente responsable: Ing. Laura Paredes');
    asignatura.selectedIndex = 2;
    asignatura.dispatchEvent(new Event('change'));
    await asentar();
    expect(html().querySelector('#asig0-ay')!.textContent).toBe('Sin docente responsable en este período.');
  });

  it('propone el cierre que calcula el servidor y muestra los días que no cuentan', async () => {
    await poner('#inicio', '2026-12-28');
    servidor.expectOne(`${API}/cierre-propuesto?desde=2026-12-28`).flush({ hasta: '2027-01-04', noLaborables: [{ desde: '2027-01-01', hasta: '2027-01-01', descripcion: 'Año Nuevo' }] });
    await asentar();
    expect(html().querySelector<HTMLInputElement>('#fin')!.value).toBe('2027-01-04');
    expect(html().textContent).toContain('Año Nuevo (01/01/2027)');
  });

  it('si falla la subida de las bases conserva el borrador creado y no crea otro al repetir', async () => {
    await elegirBases('bases.docx');
    expect(html().querySelector('#bases-err')!.textContent).toBe('El archivo debe ser PDF.');
    await elegirBases('bases.pdf');
    boton('Guardar borrador').click();
    servidor.expectOne({ method: 'POST', url: API }).flush(GUARDADA);
    servidor.expectOne(`${API}/40/bases`).flush({ errores: { bases: 'El archivo no es un PDF válido.' } }, { status: 400, statusText: 'Bad Request' });
    await asentar();
    expect(html().querySelector('#bases-err')!.textContent).toBe('El archivo no es un PDF válido.');
    boton('Guardar borrador').click();
    const segundo = servidor.expectOne({ method: 'PUT', url: `${API}/40` });
    expect(segundo.request.body.revision).toBe(1);
    segundo.flush({ ...GUARDADA, revision: 2 });
    servidor.expectOne(`${API}/40/bases`).flush({ ...GUARDADA, revision: 3, bases: { nombre: 'bases.pdf', tamano: 8 } });
    await asentar();
    expect(navegar).toHaveBeenCalledWith(['/coordinador/convocatorias', 40, 'editar'], { replaceUrl: true });
  });

  it('publica después de confirmar', async () => {
    boton('Publicar convocatoria').click();
    servidor.expectOne(`${API}/comprobacion?conBases=false`).flush(null);
    await asentar();
    TestBed.inject(Confirmacion).responder(true);
    await asentar();
    servidor.expectOne({ method: 'POST', url: API }).flush(GUARDADA);
    const publicacion = servidor.expectOne(`${API}/40/publicacion`);
    expect(publicacion.request.body.revision).toBe(1);
    publicacion.flush({ ...GUARDADA, etapa: 'PUBLICADA' });
    await asentar();
    expect(navegar).toHaveBeenCalledWith(['/coordinador/convocatorias', 40]);
  });
});
