import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Certificados } from './certificados';

const fila = (idAyudantia: number, estudiante: string) => ({
  idAyudantia, estudiante, asignatura: 'Base de Datos I', carrera: 'Software', periodo: '2026-2027 (I)', horas: 40, actividadesSinAprobar: 0, docente: 'Ing. Laura Paredes', comentario: null, autorizadoEn: null, emitidoEn: null,
});

describe('Certificados', () => {
  it('el Decano autoriza los elegidos de una vez y la lista se actualiza', async () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
    const pantalla = TestBed.createComponent(Certificados);
    pantalla.detectChanges();
    const servidor = TestBed.inject(HttpTestingController);
    const lista = () => servidor.expectOne((r) => r.method === 'GET' && r.url === '/api/v1/ayudantias/certificados' && r.params.get('situacion') === 'POR_AUTORIZAR');
    const turno = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };
    lista().flush({ contenido: [fila(4, 'Ríos María'), fila(5, 'Andrade Carlos')], pagina: 0, tamano: 20, total: 2 });
    await turno();
    const html = pantalla.nativeElement as HTMLElement;
    const autorizar = html.querySelector<HTMLButtonElement>('.hoja-cab .btn-primario')!;
    expect(autorizar.disabled).toBe(true);
    html.querySelector<HTMLInputElement>('.hoja-cab input')!.click();
    await turno();
    expect(autorizar.textContent).toContain('Autorizar 2');
    autorizar.click();
    await turno();
    html.querySelector<HTMLButtonElement>('dialog[open] .btn-primario')!.click();
    const envio = servidor.expectOne((r) => r.method === 'POST');
    expect(envio.request.body).toEqual({ ayudantias: [4, 5], resolucion: null });
    envio.flush(null, { status: 204, statusText: '' });
    await turno();
    lista().flush({ contenido: [], pagina: 0, tamano: 20, total: 0 });
    await turno();
    expect(html.textContent).toContain('No hay certificados por autorizar.');
  });
});
