const { test, expect, pdf } = require('./apoyo');

const ayudantia = process.env.SGAC_AYUDANTIA;
/** Una terminada por cada recorrido, con dos candidatos a reemplazarla. */
const terminadas = (process.env.SGAC_TERMINADAS ?? '').split(' ');

test('la ayudante registra una actividad y la docente la aprueba (CU-35, CU-36)', async ({ page, persona, orden }, info) => {
  const tema = `Tutoría ${info.project.name} ${Date.now() % 100000}`;
  const mia = `/estudiante/ayudantias/${ayudantia}`;
  await persona.ingresar('maria.rios@uteq.edu.ec');
  await page.goto(mia);
  await page.getByRole('link', { name: 'Registrar actividad' }).waitFor();
  await persona.revisar('Mi ayudantía');
  for (const vista of ['planificacion', 'informes', 'horas', 'datos', 'cierre']) {
    await page.goto(`${mia}?ver=${vista}`);
    await page.waitForLoadState('networkidle');
    await persona.revisar(`Mi ayudantía: ${vista}`);
  }
  await page.goto(mia);
  await persona.pulsar(page.getByRole('link', { name: 'Registrar actividad' }));
  await page.locator('#a-tem').waitFor();
  await persona.revisar('Registrar actividad');
  // Cada recorrido usa otro día: no puede haber dos actividades a la misma hora
  const dia = new Date(Date.now() - (3 + orden) * 86_400_000).toISOString().slice(0, 10);
  for (const [id, valor] of [['a-fec', dia], ['a-ini', '08:00'], ['a-fin', '09:30']]) { await persona.llegar(page.locator(`#${id}`)); await page.locator(`#${id}`).fill(valor); }
  for (const [id, valor] of [['a-tip', { index: 1 }], ['a-mod', 'VIRTUAL']]) { await persona.llegar(page.locator(`#${id}`)); await page.locator(`#${id}`).selectOption(valor); }
  await persona.escribir(page.locator('#a-tem'), tema);
  await persona.llegar(page.locator('#a-evi'));
  await page.locator('#a-evi').setInputFiles(pdf);
  await persona.pulsar(page.getByRole('button', { name: 'Registrar', exact: true }));
  await page.getByText(tema).first().waitFor();
  await persona.revisar('Actividad registrada');
  await page.goto('/avisos');
  await page.locator('h1').waitFor();
  await persona.revisar('Avisos');

  await persona.ingresar('laura.paredes@uteq.edu.ec');
  await page.goto('/docente/actividades');
  await page.getByRole('link', { name: tema }).waitFor();
  await persona.revisar('Actividades por validar');
  await persona.pulsar(page.getByRole('link', { name: tema }));
  await page.getByRole('button', { name: 'Aprobar' }).waitFor();
  await persona.revisar('Actividad por validar');
  await persona.pulsar(page.getByRole('button', { name: 'Aprobar' }));
  await expect(page.getByText('Aprobada', { exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Observar' }), 'lo aprobado es definitivo').toHaveCount(0);
  await persona.revisar('Actividad aprobada');
  await page.goto('/docente/postulaciones');
  await page.locator('h1').waitFor();
  await persona.revisar('Postulaciones del docente');
});

test('el reemplazo sigue el orden de la calificación final (CU-32)', async ({ page, persona, orden }) => {
  await persona.ingresar('jorge.salazar@uteq.edu.ec');
  await page.goto(`/coordinador/ayudantias/${terminadas[orden]}?ver=cierre`);
  await persona.pulsar(page.getByRole('link', { name: 'Designar reemplazo' }));
  const fila = (nombre) => page.getByRole('row', { name: new RegExp(nombre) });
  await expect(fila('Primero')).toContainText('Le toca');
  await expect(fila('Segundo').getByRole('link'), 'no se puede saltar el orden').toHaveCount(0);
  await persona.revisar('Orden de reemplazo');

  await persona.pulsar(page.getByRole('button', { name: 'No acepta o no puede' }));
  await page.locator('dialog[open]').waitFor();
  await persona.revisar('No acepta o no puede');
  await persona.escribir(page.locator('#r-mot'), 'Trabaja en ese horario');
  await persona.llegar(page.locator('#r-arc'));
  await page.locator('#r-arc').setInputFiles(pdf);
  await persona.pulsar(page.getByRole('button', { name: 'Registrar', exact: true }));
  await expect(fila('Primero')).toContainText('Trabaja en ese horario');
  await persona.revisar('Siguiente candidato');

  await persona.pulsar(fila('Segundo').getByRole('link', { name: /^Designar a/ }));
  await page.locator('#d-doc').waitFor();
  await persona.revisar('Designar reemplazo');
  await persona.llegar(page.locator('#d-doc'));
  await page.locator('#d-doc').selectOption({ index: 1 });
  await persona.pulsar(page.getByRole('button', { name: 'Designar', exact: true }));
  await expect(page.locator('h1')).toContainText('Segundo');
  await persona.revisar('Ayudantía del reemplazo');
});
