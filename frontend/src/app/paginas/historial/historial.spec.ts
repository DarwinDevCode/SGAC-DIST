import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HistorialDeEstudiante } from './historial';

const CONCURSOS = {
  nombre: 'María Ríos', correo: 'maria.rios@uteq.edu.ec', hechos: [
    { fecha: '2026-11-20', tipo: 'RESULTADO', idPostulacion: 1, asignatura: 'Base de Datos I', periodo: '2026-2027 (II)', estado: 'GANADORA', detalle: 'Puesto 1, 36,50 puntos' },
    { fecha: '2026-11-02', tipo: 'POSTULACION', idPostulacion: 1, asignatura: 'Base de Datos I', periodo: '2026-2027 (II)', estado: 'GANADORA', detalle: null },
  ],
};
const AYUDANTIAS = [{ fecha: '2026-11-23', tipo: 'DESIGNACION', idAyudantia: 4, asignatura: 'Base de Datos I', periodo: '2026-2027 (II)', detalle: '6,5 horas por semana' }];

describe('HistorialDeEstudiante', () => {
  const abrir = async () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    const pantalla = TestBed.createComponent(HistorialDeEstudiante);
    pantalla.componentRef.setInput('id', '9');
    pantalla.detectChanges();
    const servidor = TestBed.inject(HttpTestingController);
    const html = pantalla.nativeElement as HTMLElement;
    return { html, concursos: () => servidor.expectOne('/api/v1/historial/9'), ayudantias: () => servidor.expectOne('/api/v1/ayudantias/historial/9'), titulos: () => [...html.querySelectorAll('.linea .fuerte')].map((x) => x.textContent), estable: () => pantalla.whenStable() };
  };

  it('ordena en una sola lista lo que llega de los dos servicios', async () => {
    const p = await abrir();
    p.ayudantias().flush(AYUDANTIAS);
    await p.estable();
    expect(p.titulos()).toEqual([]);
    p.concursos().flush(CONCURSOS);
    await p.estable();
    expect(p.titulos()).toEqual(['Designación como ayudante', 'Resultado del concurso', 'Postulación']);
    expect(p.html.querySelector('time')!.textContent).toBe('23/11/2026');
  });

  it('con un servicio detenido muestra la otra parte y lo indica', async () => {
    const p = await abrir();
    p.concursos().flush(CONCURSOS);
    p.ayudantias().flush({ status: 503, detail: 'El servicio no está disponible.' }, { status: 503, statusText: '' });
    await p.estable();
    expect(p.titulos().length).toBe(2);
    expect(p.html.textContent).toContain('No se pudieron consultar las ayudantías.');
    p.html.querySelector<HTMLButtonElement>('.franja button')!.click();
    p.concursos().flush(CONCURSOS);
    p.ayudantias().flush(AYUDANTIAS);
    await p.estable();
    expect(p.titulos().length).toBe(3);
    expect(p.html.textContent).not.toContain('No se pudieron consultar');
  });
});
