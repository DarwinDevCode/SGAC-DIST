const { test: base, expect } = require('@playwright/test');
const axe = require('node:fs').readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8');

const pdf = { name: 'documento.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 prueba') };

/** Acciones de quien no usa el ratón, y la revisión de cada pantalla. Un error de la página también hace fallar la prueba. */
const test = base.extend({
  persona: async ({ page }, usar) => {
    const errores = [];
    page.on('pageerror', (e) => errores.push(e.message));
    page.on('console', (m) => { if (m.type() === 'error' && !/40[0-9]|Failed to load/.test(m.text())) errores.push(m.text()); });

    /** Avanza con el tabulador hasta el elemento. */
    const llegar = async (elemento) => {
      await elemento.waitFor({ state: 'attached' });
      for (let i = 0; i < 90; i++) {
        if (await elemento.evaluate((e) => e === document.activeElement)) return;
        await page.keyboard.press('Tab');
      }
      throw new Error(`No se llega con el teclado a ${elemento}`);
    };
    const persona = {
      llegar,
      escribir: async (elemento, texto) => { await llegar(elemento); await page.keyboard.press('Control+A'); await page.keyboard.type(texto); },
      pulsar: async (elemento) => { await llegar(elemento); await page.keyboard.press('Enter'); },
      /** WCAG 2.1 A y AA, y que nada se salga a lo ancho. No detiene el recorrido: se ven todas las fallas a la vez. */
      revisar: async (pantalla) => {
        await page.waitForTimeout(350); // termina la transición de entrada: a medias, axe mide otro contraste
        const sobra = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
        expect.soft(sobra, `${pantalla}: se desplaza a lo ancho`).toBeLessThanOrEqual(0);
        await page.evaluate(axe);
        const r = await page.evaluate(() => window.axe.run(document, { runOnly: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'] }));
        expect.soft(r.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 2).map((n) => n.html.slice(0, 160)).join(' || ')}`), `${pantalla}: accesibilidad`).toEqual([]);
      },
      ingresar: async (correo, clave = process.env.SGAC_CLAVE) => {
        await page.context().clearCookies();
        if (page.url().startsWith('http')) await page.evaluate(() => localStorage.clear());
        await page.goto('/ingresar');
        await persona.escribir(page.locator('#correo'), correo);
        await persona.escribir(page.locator('#clave'), clave);
        await page.keyboard.press('Enter');
        await page.waitForURL((u) => !u.pathname.includes('ingresar'));
      },
    };
    await usar(persona);
    expect(errores, 'errores de la página').toEqual([]);
  },
  /** Distinto en cada navegador y tamaño: los cuatro recorridos van a la vez sobre el mismo ambiente. */
  orden: async ({}, usar, info) => { await usar(info.project.metadata.orden); },
});

module.exports = { test, expect, pdf };
