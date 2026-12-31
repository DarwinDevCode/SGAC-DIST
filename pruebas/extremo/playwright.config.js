// Usa Chrome y Edge ya instalados en el equipo: no descarga navegadores.
// extremo.ps1 prepara el ambiente y pasa la dirección y los datos por variables de entorno.
const { defineConfig } = require('@playwright/test');

const pantallas = [['chrome', 1280], ['chrome', 360], ['msedge', 1280], ['msedge', 360]];

module.exports = defineConfig({
  testDir: '.',
  outputDir: 'resultados',
  fullyParallel: true,
  workers: 4,
  timeout: 240_000,
  expect: { timeout: 15_000 },
  reporter: 'list',
  use: { baseURL: process.env.SGAC_BASE, ignoreHTTPSErrors: true, locale: 'es-EC', actionTimeout: 15_000, screenshot: 'only-on-failure', trace: 'retain-on-failure' },
  projects: pantallas.map(([channel, width], orden) => ({ name: `${channel} ${width}px`, metadata: { orden }, use: { channel, viewport: { width, height: 800 } } })),
});
