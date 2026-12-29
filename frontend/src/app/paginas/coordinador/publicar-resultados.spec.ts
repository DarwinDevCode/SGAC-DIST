import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import type { Convocatoria } from '../../api/tipos';
import { PublicarResultados } from './publicar-resultados';

describe('PublicarResultados', () => {
  it('muestra qué falta en la resolución y avisa cuando se publicó', async () => {
    HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const pantalla = TestBed.createComponent(PublicarResultados);
    pantalla.componentRef.setInput('convocatoria', { id: 12 } as Convocatoria);
    const publicadas: Convocatoria[] = [];
    pantalla.componentInstance.publicada.subscribe((c) => publicadas.push(c));
    pantalla.componentInstance.abrir();
    pantalla.detectChanges();
    const html: HTMLElement = pantalla.nativeElement;
    const servidor = TestBed.inject(HttpTestingController);
    const publicar = () => [...html.querySelectorAll('button')].find((b) => b.textContent!.trim() === 'Publicar')!.click();
    publicar();
    const primero = servidor.expectOne('/api/v1/convocatorias/12/resultados');
    expect(primero.request.body).toEqual({ resolucion: { organo: 'Consejo Directivo', numero: '', fecha: null } });
    primero.flush({ errores: { 'resolucion.numero': 'Escribe el número de la resolución.' } }, { status: 400, statusText: 'bad request' });
    await new Promise((r) => setTimeout(r));
    pantalla.detectChanges();
    expect(html.textContent).toContain('Escribe el número de la resolución.');
    publicar();
    servidor.expectOne('/api/v1/convocatorias/12/resultados').flush({ id: 12, etapa: 'RESULTADOS_PUBLICADOS' });
    await new Promise((r) => setTimeout(r));
    expect(publicadas).toHaveLength(1);
  });
});
