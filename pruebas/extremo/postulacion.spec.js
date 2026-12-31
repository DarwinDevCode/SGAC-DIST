const { randomUUID } = require('node:crypto');
const { test, expect, pdf } = require('./apoyo');

const convocatoria = process.env.SGAC_CONVOCATORIA;
/** Una cédula ficticia con el dígito verificador correcto. */
const cedula = (n) => {
  const d = [...('12' + String(n).padStart(7, '0'))].map(Number);
  const suma = d.reduce((a, x, i) => a + (i % 2 ? x : x * 2 > 9 ? x * 2 - 9 : x * 2), 0);
  return d.join('') + ((10 - (suma % 10)) % 10);
};

test('un estudiante crea su cuenta y postula (CU-02, CU-16)', async ({ page, persona, orden }) => {
  const corrida = Date.now() % 100000;
  const correo = `extremo${corrida}n${orden}@uteq.edu.ec`;
  const clave = `Prueba-${randomUUID()}`;
  await page.goto('/crear-cuenta');
  await page.locator('#cedula').waitFor();
  await persona.revisar('Crear cuenta');
  const datos = { nombres: 'Lucía', apellidos: `Vera ${'ABCD'[orden]}`, cedula: cedula(corrida * 10 + orden), correo, clave, confirmacion: clave };
  for (const [id, valor] of Object.entries(datos)) await persona.escribir(page.locator(`#${id}`), valor);
  await persona.pulsar(page.getByRole('button', { name: 'Crear cuenta' }));
  await page.waitForURL(/ingresar/);
  await persona.revisar('Iniciar sesión');
  await persona.ingresar(correo, clave);
  await page.waitForURL(/convocatorias/);

  // La cuenta llega a Concurso por un evento
  const postular = page.getByRole('link', { name: /Postular/ }).first();
  await expect(async () => {
    await page.goto(`/estudiante/convocatorias/${convocatoria}`);
    await page.locator('h1').waitFor();
    await expect(postular).toBeVisible({ timeout: 500 });
  }).toPass({ timeout: 20_000 });
  await persona.revisar('Convocatoria');
  await persona.pulsar(postular);

  const continuar = page.getByRole('button', { name: 'Continuar' });
  await page.locator('#semestre').waitFor();
  await persona.revisar('Postular: datos');
  await persona.pulsar(continuar);
  await page.locator('.error-campo').first().waitFor();
  await persona.revisar('Postular: errores');
  await persona.llegar(page.locator('#carrera'));
  await page.locator('#carrera').selectOption({ index: 1 });
  for (const [id, valor] of Object.entries({ semestre: '6', malla: '62,5', calificacion: '9,1', horas: '10' })) await persona.escribir(page.locator(`#${id}`), valor);
  await persona.llegar(page.locator('input[name=practica]').first());
  await page.keyboard.press('Space');
  await persona.pulsar(continuar);
  await page.locator('input[type=file]').first().waitFor({ state: 'attached' });
  await persona.revisar('Postular: documentos');
  for (const archivo of await page.locator('input[type=file]').all()) { await persona.llegar(archivo); await archivo.setInputFiles(pdf); }
  await persona.pulsar(continuar);
  await page.getByRole('button', { name: 'Enviar postulación' }).waitFor();
  await persona.revisar('Postular: revisión');
  await persona.pulsar(page.getByRole('button', { name: 'Enviar postulación' }));
  await page.locator('dialog[open]').waitFor();
  await persona.revisar('Postular: confirmación');
  await persona.pulsar(page.getByRole('button', { name: 'Enviar', exact: true }));
  await page.waitForURL(/estudiante\/postulaciones/);
  await page.locator('h1').waitFor();
  await persona.revisar('Postulación enviada');
  await page.goto('/estudiante/postulaciones');
  await page.locator('table, .lista, .hoja').first().waitFor();
  await persona.revisar('Mis postulaciones');

  await persona.ingresar('jorge.salazar@uteq.edu.ec');
  await page.goto('/coordinador/postulaciones');
  await page.getByRole('link', { name: new RegExp(`Vera ${'ABCD'[orden]}`) }).first().waitFor();
  await persona.revisar('Postulaciones del coordinador');
});
