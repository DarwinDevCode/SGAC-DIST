# Informe final del desarrollo

**30/12/2026 · SGAC, versión 1.** Las cifras salen de las pruebas del repositorio. Nada de lo que aparece aquí ha sido aprobado todavía por el tutor ni por el docente, salvo donde se indique.

## Resumen

El proceso completo funciona de extremo a extremo: convocatoria, postulación, selección, designación, seguimiento, cierre y certificado. Están implementados **55 de los 56 requisitos funcionales** de la versión 1 y sus 47 casos de uso. Falta el envío por correo (RF-019), que depende de un servicio no autorizado (S10).

Quedan por hacer cuatro cosas que no dependen del código: activar el reglamento con su resolución real, medir el rendimiento en el servidor, probar con estudiantes y resolver las preguntas para el tutor.

## Plan y resultado

| Incremento | Contenido | Tope | Terminado |
|:-:|---|---|---|
| 1 | Base, acceso, cuentas y catálogos | 29/12 | 28/12 |
| 2 | Reglamento y convocatorias | 02/01 | 28/12 |
| 3 | Postulación, dos instancias y respaldo | 07/01 | 29/12 |
| 4 | Revisión, admisión, avisos y alertas | 12/01 | 29/12 |
| 5 | Comisión, calificación, resultados y réplica | 17/01 | 29/12 |
| 6 | Designación | 21/01 | 29/12 |
| 7 | Planificación, actividades, horas e informes | 26/01 | 30/12 |
| 8 | Incumplimientos, terminación, reemplazo y certificado | 31/01 | 30/12 |
| 9 | Reglamentos, calendario, reportes e historial | 05/02 | 30/12 |
| D | Verificación final y documentos | 12/02 | 30/12 |

Los incrementos 1 a 5 están aprobados por el responsable del proyecto. No hubo que recortar ningún requisito.

**Diferencias con el plan**

- **La cobertura de las pantallas no llega a la meta:** 71,5 % de las líneas, frente al 80 %. Quedan por debajo el marco, el acceso, el administrador, el gestor normativo, `comun`, el historial, `api`, el coordinador y el seguimiento.
- **RNF-023 sin una interfaz aparte.** Concurso y Ayudantías reciben los datos académicos por eventos y no saben de dónde salieron, que es lo que el requisito busca.
- Las demás decisiones posteriores al diseño están en [CAMBIOS](CAMBIOS.md).

## Cobertura de casos de uso

| Módulo | Casos de uso | RF | Pruebas en |
|---|---|---|---|
| Acceso y cuentas | CU-01, CU-04 a CU-09 | 001 a 008, 053 | `acceso`, `incremento-1` |
| Avisos | CU-02, CU-03 | 018 (019 pendiente) | `avisos`, `incremento-4` |
| Reglamento | CU-10 a CU-12 | 050 a 052, 055 a 057 | `concurso`, `incremento-9` |
| Convocatoria | CU-13 a CU-15 | 009, 010, 058 | `concurso`, `incremento-2` y `4` |
| Postulación | CU-16 a CU-22 | 011 a 017, 059 | `concurso`, `incremento-3` y `4` |
| Selección | CU-23 a CU-30 | 020 a 026, 054, 060, 061 | `concurso`, `incremento-5` |
| Designación | CU-31, CU-33 | 027, 062 | `ayudantias`, `incremento-6` |
| Seguimiento | CU-34 a CU-39 | 028 a 033 | `ayudantias`, `incremento-7` |
| Cierre | CU-32, CU-40 a CU-44 | 034 a 039, 063 | `ayudantias`, `incremento-8` |
| Reportes e historial | CU-45 a CU-47 | 040 a 042 | ambos, `incremento-9` |

## Pruebas

Verificación final del 30/12/2026.

| Nivel | Cantidad | Resultado |
|---|---:|---|
| Servidor: unitarias, de integración con PostgreSQL y RabbitMQ reales, de contrato y de arquitectura | 248 | Pasan |
| Pantallas | 96 | Pasan |
| Distribuidas, de recuperación, migraciones, volumen y carga: 15 guiones, desde un clon limpio | 243 comprobaciones | Pasan |
| Extremo a extremo en Chrome y Edge, a 1280 y 360 píxeles | 3 recorridos en 4 combinaciones, 29 pantallas | Pasan |

Las pruebas del servidor recorren el **95,6 % de las líneas**; ningún módulo baja del 90 %. La meta era 80 %. Las de pantallas recorren el **71,5 %**, por debajo de la meta. El detalle, por partes y con las ramas, está en [MEDICIONES](MEDICIONES.md#cobertura-de-las-pruebas-31122026).

El 31/12/2026, después de corregir el reemplazo, las actividades y los informes de labores, se repitieron desde otro clon limpio 13 de los 15 guiones (213 comprobaciones) y los recorridos, sin fallas. Los de volumen y carga no se repitieron: miden partes que no cambiaron.

En la primera pasada desde el clon, la prueba de la réplica se detuvo al preparar su ambiente por un error del propio guion. Se corrigió y se repitió completa, sin fallas. No se encontraron contraseñas en los cambios.

## Requisitos no funcionales

| Resultado | Requisitos |
|---|---|
| Comprobados | 001 a 010 (salvo Firefox), 012 a 015, 018, 019, 021, 022, 024 (revisión automática), 025 a 027 |
| Pendientes de una acción de la Facultad | **011** (prueba con 10 estudiantes), **016** (instalar en el servidor asignado), **020** (medir en ese servidor), **028** (definir cuánto tiempo se conservan los datos) |
| Cumplidos con documentos | 017: README, contratos de la API, [despliegue](../MANUAL_DESPLIEGUE.md), [usuario](../MANUAL_USUARIO.md) y [arquitectura](../DIS-03_Arquitectura_v2.0.md) |

Las cifras están en [MEDICIONES](MEDICIONES.md).

## Conceptos distribuidos y su evidencia

| Concepto | Evidencia |
|---|---|
| Servicios por dominio y base por servicio | Concurso no encuentra las bases de los demás. Con Concurso detenido se designa, se registran actividades y se descargan certificados |
| *Gateway* e identidad distribuida | 401, 404 y 429. Con Acceso detenido, las sesiones abiertas siguen trabajando |
| Eventos y bandeja de salida | Con RabbitMQ detenido se guarda; al volver, todo llega |
| Consumidor idempotente y orden | Enviar todo dos veces no duplica nada; un cambio antiguo no reemplaza a uno nuevo |
| Cola de descartes | El mensaje inválido se aparta, se alerta y los siguientes se procesan |
| *Circuit breaker* | 503 con un mensaje claro y sin espera cuando el servicio sigue caído |
| Consistencia fuerte | Dos envíos, dos cierres, dos designaciones o dos autorizaciones a la vez: se guarda uno |
| Réplicas de servicio | Una instancia terminada a la fuerza: 200 consultas sin errores y 350 postulaciones sin pérdidas |
| Réplica de datos | Se vuelve a consultar en 4,9 s y a guardar 8 s después de promoverla |
| Procesamiento distribuido | 210 actas: 76 por segundo con dos instancias y 48 con una. Una sola por asignatura |
| Trazas | Un identificador recorre web, *gateway*, servicio y aviso |

La [guía de demostración](../DEMOSTRACION.md) permite repetirlas en 20 minutos.

## Pendientes

**De la Facultad y el tutor**

1. Número, fecha y vigencia de la resolución que aprueba el reglamento. **Sin ella no se publica ninguna convocatoria real.**
2. Las [17 preguntas para el tutor](CAMBIOS.md#preguntas-para-el-tutor). Cada una tiene una respuesta provisional en funcionamiento.
3. El servidor, su nombre y su certificado.
4. Autorización del servicio de correo, si se quiere RF-019.
5. Plazo de conservación de los datos personales.

**Del docente y el grupo**

6. PA-01 a PA-03: rúbrica, acuerdo del grupo y aceptación de un mismo sistema para la práctica y la asignatura.

**De comprobación**

7. RNF-020 en el servidor, con el procedimiento de [MEDICIONES](MEDICIONES.md#rnf-020-limitación-del-ambiente-local-y-cómo-medirlo-en-el-servidor).
8. Prueba con 10 estudiantes (RNF-011), Firefox y un lector de pantalla.

## Riesgos abiertos

| Riesgo | Efecto | Qué hacer |
|---|---|---|
| La resolución del reglamento no llega a tiempo | El sistema se entrega sin poder usarse con datos reales | Pedirla ya: es lo que más bloquea |
| PA-01 a PA-03 contradicen la arquitectura | Habría que rehacer parte del trabajo | Confirmarlo antes de E3 (18/01) |
| Un solo servidor | Si falla, el sistema se detiene | Respaldo diario en otro equipo y ensayo de restauración cada período |
| Una sola persona conoce el sistema | Mantenimiento difícil después del 12/02 | Entregar los manuales y hacer una sesión con quien lo administre |
| Se registra el correo de otra persona | Cuenta con identidad falsa | Aceptado por el responsable el 28/12/2026. Se resuelve cuando haya correo |
| Spring Boot 4.1 y Angular 21 dejan de recibir correcciones a mediados de 2027 | Vulnerabilidades sin corregir | Planificar la actualización para el primer semestre |

## Recomendaciones

1. Presentar el sistema al tutor con las preguntas pendientes en la mano: varias se responden mejor viendo la pantalla.
2. Instalarlo cuanto antes en el servidor real y repetir ahí `carga.ps1` y el ensayo de restauración.
3. Hacer una convocatoria de prueba con una carrera antes de usarlo en toda la Facultad.
4. Repetir `mvnw verify`, `npm run cobertura` y `pruebas\extremo\extremo.ps1` antes de instalar cada cambio.
