# ADR-009 · Cliente Angular a partir del cascarón

**Estado:** Propuesta · 24/12/2026

## Contexto

`cascaron-sgac` tiene las pantallas de la versión 1, con navegación por rol y contraste verificados, pero lee datos simulados.

## Decisión

Copiar al nuevo repositorio el sistema visual, el marco y los componentes. Cada pantalla entra en su incremento, conectada a la API. La carpeta `demo/` no se copia.

Una sola aplicación, con carga diferida por área. Los tipos de la API se generan desde OpenAPI.

## Alternativas

- **El frontend de SGAC-FINAL:** tiene la compilación fallida registrada, rutas inexistentes y reglas contrarias a la ERS.
- **Páginas del servidor (DA-10):** descartaría el cascarón.
- **Un microfrontend por servicio:** complejidad sin varios equipos que la aprovechen.

## Consecuencias

- Hay que agregar los estados de carga y error, que la simulación no necesitaba.
- Las 233 comprobaciones del cascarón orientan los casos de prueba del servidor.

## Relación

RNF-009 a RNF-011, RNF-024 · consumo de API, degradación parcial (CU-47) · DA-10.
