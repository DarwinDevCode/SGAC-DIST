import { HttpClient, HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { pedirArchivo } from './archivo';
import { leerProblema } from './problema';

describe('pedirArchivo', () => {
  it('muestra el mensaje de la API aunque la respuesta llegue como archivo', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const pedido = firstValueFrom(pedirArchivo(TestBed.inject(HttpClient), '/acta')).catch((e: HttpErrorResponse) => leerProblema(e));
    TestBed.inject(HttpTestingController).expectOne('/acta').flush(new Blob(['{"detail":"El acta todavía no está lista."}']), { status: 409, statusText: 'Conflict' });
    expect(await pedido).toMatchObject({ estado: 409, mensaje: 'El acta todavía no está lista.' });
  });
});
