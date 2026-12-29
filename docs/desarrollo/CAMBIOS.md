# Cambios en las decisiones

Los documentos de las fases A y B quedaron congelados el 28/12/2026. Cuando una decisión cambia, se anota aquí y esta anotación prevalece.

| Fecha | Decisión | Motivo | Documentos afectados |
|---|---|---|---|
| 28/12/2026 | Se confirma la arquitectura B. PA-01 a PA-03 dejan de bloquear el desarrollo | Decisión del responsable, con el supuesto de que el sistema se usará en la práctica y en Aplicaciones Distribuidas. Si una respuesta lo contradice, se evalúa el impacto antes de seguir | B1, B2 §3, preguntas abiertas |
| 28/12/2026 | Fechas tope nuevas: I1 29/12, I2 02/01, I3 07/01, I4 12/01, I5 17/01, I6 21/01, I7 26/01, I8 31/01, I9 05/02, verificación final 12/02 | El desarrollo empezó el 28/12. E3 (18 al 24/01) y el 12/02 no se mueven; el concurso completo queda listo antes de que empiece E3 | B2 §3 |
| 28/12/2026 | Las piezas se eligen por lo que el SGAC necesita para operar, no por la rúbrica. El resultado está en la tabla siguiente | Criterio fijado por el responsable | B2 §3.1 y §3.2, ADR-004 |
| 28/12/2026 | Contraseña de al menos 8 caracteres, configurable | «No vacía» es insuficiente para un sistema publicado en la red. Se puede cambiar sin modificar el código | PA-12 |
| 28/12/2026 | Se agrega Bouncy Castle (`bcprov`) | Spring Security la necesita para proteger las contraseñas con Argon2, que ya estaba decidido | ADR-010 |
| 28/12/2026 | El *gateway* repite un GET solo si se corta la conexión, no si se agota la espera | Repetir una consulta a un servicio lento aumenta su carga y duplica la espera de la persona | ADR-006, B1 §8 |
| 28/12/2026 | El repositorio es público. Se quitaron de A2 los nombres de repositorios de terceros y de uno privado propio | El responsable decidió publicarlo; esos datos no hacen falta para entender el análisis | A2 §1, B2, PA-07 |

## Piezas distribuidas: qué necesita el SGAC en producción

| Pieza | Decisión | Por qué |
|---|---|---|
| Réplica de la base del concurso | **Parte del sistema** (I5) | El respaldo diario puede perder un día de postulaciones; la réplica, casi nada. Protege de la caída del servidor solo si está en otro equipo: así se documentará |
| Segunda instancia de Concurso | **Parte del sistema** (I3) | Permite actualizar o perder una instancia sin cerrar la inscripción (RNF-014) y ayuda con RNF-020 |
| Procesamiento de documentos en lote | **Parte del sistema** (I5) | Generar cientos de documentos no debe ocupar a quien atiende la pantalla (RNF-022) |
| Registros correlacionados | **Parte del sistema** (I1) | Con un mismo identificador se sigue una solicitud por todos los servicios (RNF-025) |
| Trazas entre servicios | **Parte del sistema** (I1) | El identificador anterior sale de ellas y casi no cuestan. Enviarlas a un panel es opcional |
| Alerta de la cola de descartes | **Parte del sistema** (I4) | Un mensaje descartado sin que nadie lo sepa es un aviso o una copia que falta (RNF-025) |
| Respaldo y restauración | **Parte del sistema** (I3, con ensayo de restauración en I5) | RNF-015. Desde I3 hay postulaciones y archivos que no se pueden perder |
| Panel de Grafana | Opcional | Ayuda a diagnosticar, pero el sistema opera sin él |

**Qué se recorta ahora primero:** panel de Grafana; RF-057; RF-055 y RF-056; RF-041, RF-042 y RF-031; RF-062 y RF-063; los demás requisitos importantes, según acuerdo con el tutor. Ninguna pieza marcada como parte del sistema se recorta antes que estos.
