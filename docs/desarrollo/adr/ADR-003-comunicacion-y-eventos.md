# ADR-003 · REST hacia el cliente y eventos entre servicios

**Estado:** Propuesta · 24/12/2026, actualizada el 28/12/2026

## Contexto

El cliente necesita respuestas inmediatas. Entre servicios, en cambio, casi todo son hechos ya ocurridos: «se publicaron los resultados», «terminó una ayudantía». Publicar con 350 postulantes debe responder en menos de 3 s (RNF-022) y ningún aviso puede perderse.

## Decisión

- REST con OpenAPI entre el cliente y los servicios.
- Eventos por RabbitMQ entre servicios, guardados en la **bandeja de salida** durante la misma transacción del cambio.
- Publicación en lotes, con confirmación. Enviar los eventos de uno en uno por ciclo retrasaría los avisos cuando se acumulan.
- Un solo evento por publicación de resultados, con todos los destinatarios.
- Consumidores idempotentes, tres reintentos y cola de descartes.
- Solo dos llamadas síncronas entre servicios, por `/interno`, con 2 s de espera y *circuit breaker*:
  - Concurso y Ayudantías piden a Acceso un dato que aún no llegó.
  - Acceso pregunta a Concurso si una asignatura tiene ofertas antes de cambiarla de carrera.

## Alternativas

- **REST entre servicios para todo:** la caída de uno detiene a los demás.
- **Kafka:** aporta volumen e historial que no se necesitan.
- **Colas en PostgreSQL:** más simples, pero obligarían a compartir base entre servicios.
- **gRPC:** sin ventaja para dos llamadas.
- **Evento con una marca local en Acceso**, para la asignatura ofertada: no depende de que Concurso responda, pero exige una tabla, dos eventos y deshacer cambios ya aceptados. Es demasiado para una operación poco frecuente.

## Consecuencias

- El proceso continúa aunque Avisos o RabbitMQ estén caídos.
- Las copias pueden estar atrasadas; la interfaz debe decirlo cuando importe.
- Acceso publica eventos, pero no consume ninguno.
- Si Concurso no responde, no se puede cambiar la carrera de una asignatura; lo demás de Acceso sigue funcionando.
- Si una oferta se registra mientras el cambio de carrera está en camino, Concurso avisa a los administradores y la corrección es manual.
- Los eventos son contratos: agregar campos es libre; quitar o cambiar uno exige otra versión.

## Relación

RF-018, RNF-018, RNF-022 · mensajería, *outbox*, idempotencia, consistencia eventual · DA-02 y DA-05.
