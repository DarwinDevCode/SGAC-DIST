# B1 · Trazabilidad doble

**Fecha:** 24/12/2026, actualizado el 28/12/2026 · **Estado:** propuesta, pendiente de aprobación

## 1. Casos de uso y requisitos

Cubre los 47 casos de uso y los 56 requisitos funcionales de la versión 1. El asterisco señala los 17 importantes; los demás son imprescindibles. Los incrementos se describen en [B2](B2_estrategia_desarrollo.md).

| Caso de uso | RF | Servicio | Incremento |
|---|---|---|:-:|
| CU-01 Iniciar sesión | 001 | Acceso | 1 |
| CU-02 Consultar avisos | 018 | Avisos | 4 |
| CU-03 Emitir aviso | 018, 019* | Avisos | 4 |
| CU-04 Crear cuenta de estudiante | 002 | Acceso | 1 |
| CU-05 Restablecer contraseña | 053 | Acceso | 1 |
| CU-06 Gestionar cuentas y roles del personal | 003, 004 | Acceso | 1 |
| CU-07 Gestionar períodos académicos | 005 | Acceso | 1 |
| CU-08 Gestionar estructura académica | 006, 007 | Acceso | 1 |
| CU-09 Asignar docente responsable | 008 | Acceso | 1 |
| CU-10 Gestionar versiones normativas | 050 | Concurso | 9 |
| CU-11 Configurar reglas de una versión | 051, 052, 055*, 056* | Concurso | 9 |
| CU-12 Gestionar calendario no laborable | 057* | Concurso | 9 |
| CU-13 Preparar y publicar convocatoria | 009, 010 | Concurso | 2 |
| CU-14 Modificar o anular convocatoria publicada | 058* | Concurso | 4 |
| CU-15 Consultar convocatorias publicadas | 010 | Concurso | 2 |
| CU-16 Postular a una ayudantía | 011, 012, 013 | Concurso | 3 |
| CU-17 Consultar estado de la postulación | 017 | Concurso | 3 |
| CU-18 Reemplazar documento observado | 012 | Concurso | 4 |
| CU-19 Desistir de la postulación | 059* | Concurso | 3 |
| CU-20 Revisar documentos de la postulación | 014 | Concurso | 4 |
| CU-21 Registrar aval del docente | 015 | Concurso | 4 |
| CU-22 Verificar requisitos y admitir | 016 | Concurso | 4 |
| CU-23 Gestionar comisión de selección | 020, 060* | Concurso | 5 |
| CU-24 Calificar méritos | 021 | Concurso | 5 |
| CU-25 Registrar tema sorteado y citación | 022 | Concurso | 5 |
| CU-26 Calificar oposición | 023, 054 | Concurso | 5 |
| CU-27 Consolidar resultados | 024 | Concurso | 5 |
| CU-28 Generar acta de la comisión | 025* | Concurso | 5 |
| CU-29 Publicar resultados del concurso | 026 | Concurso | 5 |
| CU-30 Corregir registro cerrado | 061* | Concurso | 5 |
| CU-31 Designar ayudante | 027 | Ayudantías | 6 |
| CU-32 Seleccionar candidato de reemplazo | 036* | Ayudantías | 8 |
| CU-33 Cambiar docente responsable | 062* | Ayudantías | 6 |
| CU-34 Registrar planificación semanal | 028 | Ayudantías | 7 |
| CU-35 Registrar actividad realizada | 029 | Ayudantías | 7 |
| CU-36 Validar actividades | 030 | Ayudantías | 7 |
| CU-37 Consultar avance de horas | 031* | Ayudantías | 7 |
| CU-38 Registrar informe de labores | 032 | Ayudantías | 7 |
| CU-39 Revisar informe de labores | 033 | Ayudantías | 7 |
| CU-40 Registrar incumplimiento | 034* | Ayudantías | 8 |
| CU-41 Registrar terminación de la ayudantía | 035*, 063* | Ayudantías | 8 |
| CU-42 Registrar informe final | 037 | Ayudantías | 8 |
| CU-43 Autorizar emisión del certificado | 038 | Ayudantías | 8 |
| CU-44 Obtener certificado de cumplimiento | 039 | Ayudantías | 8 |
| CU-45 Generar reporte de actividades y horas | 040 | Ayudantías | 9 |
| CU-46 Generar reporte de resultados del concurso | 041* | Concurso | 9 |
| CU-47 Consultar historial del estudiante | 042* | Concurso y Ayudantías | 9 |

Dos casos necesitan más de un servicio:

- **CU-03** lo ejecuta Avisos, a partir de eventos que publican Concurso y Ayudantías.
- **CU-47** une en pantalla la parte de cada servicio. Si uno no responde, se muestra la otra y se indica qué falta.

## 2. Requisitos no funcionales

| RNF | Dónde se atiende | Desde |
|---|---|:-:|
| 001, 019 Rol y ámbito | Cada servicio, en operaciones y consultas | 1 |
| 002 Contraseñas | Acceso (Argon2) | 1 |
| 003 Auditoría | Disparadores en Acceso, Concurso y Ayudantías | 1 |
| 004 Datos personales | Copias con columnas mínimas; registros sin datos personales | 1 |
| 005 HTTPS | Web (Nginx) | 1 |
| 006 Archivos | Concurso y Ayudantías | 3 |
| 007, 008 Reglas como datos | Concurso; viajan a Ayudantías al publicar | 2 |
| 009, 010, 011, 024 Uso y accesibilidad | Cliente Angular | 1 |
| 012, 013, 020, 021 Rendimiento | Pruebas de carga sobre Concurso y Ayudantías | 3 y cierre |
| 014, 025 Disponibilidad y monitoreo | *Health checks*, reinicio, alertas | 1 |
| 015 Respaldo | Guiones de respaldo y restauración | 5 |
| 016 Sin licencias de pago | Todas las piezas son libres | 1 |
| 017 Documentación | README, OpenAPI, manual de despliegue | Todos |
| 018, 022 Eventos y segundo plano | Bandeja de salida, RabbitMQ y colas de trabajo | 1 |
| 023 Fuente académica desacoplada | Interfaz en Acceso, con implementación manual | 1 |
| 026 Migraciones reversibles | Flyway en cada servicio y guion de reversión | 1 |
| 027 Plantillas como datos | Concurso; copia en Ayudantías | 5 |
| 028 Retención | Procedimiento documentado; sin borrado automático en la versión 1 | Cierre |

## 3. Conceptos de Aplicaciones Distribuidas

Cada concepto aparece solo si resuelve algo del SGAC. La última columna es la evidencia prevista; **todavía no existe ninguna**.

| Concepto | Dónde | Necesidad que resuelve | Cómo se demostrará | Inc. |
|---|---|---|---|:-:|
| Servicios por dominio | Los cuatro servicios | Selección y ayudantías cambian y se usan en momentos distintos | Detener Ayudantías y completar una postulación | 1 a 6 |
| Base por servicio | Cuatro PostgreSQL con red y usuario propios | Aislar permisos y fallos | Un servicio no puede resolver ni abrir la base de otro | 1 a 6 |
| *Gateway* | `gateway` | Entrada única, token y límites | Respuestas 401, 429 y 503 controladas | 1 |
| Identidad distribuida | Acceso firma; los demás validan | Autorizar sin consultar a otro servicio (RNF-001) | Con Acceso detenido, una sesión abierta sigue trabajando hasta que vence | 1 |
| Eventos | RabbitMQ | Avisos y extensión (RF-018, RNF-018) | Publicar resultados y ver los avisos y los ganadores en Ayudantías | 1 a 6 |
| Bandeja de salida | Acceso, Concurso, Ayudantías | No perder avisos | Detener RabbitMQ, operar, reanudarlo y comprobar que todo llega | 1 |
| Consumidor idempotente | Todos los consumidores | No duplicar avisos | Reenviar el mismo evento: el número de avisos no cambia | 1 |
| Reintentos y cola de descartes | Colas de RabbitMQ | Aislar un mensaje defectuoso y alertar (RNF-025) | Publicar un evento inválido: se descarta, se avisa y los siguientes se procesan | 4 |
| *Circuit breaker* y tiempos de espera | *Gateway* y las dos llamadas entre servicios | Una falla no se propaga | Detener un servicio y medir la respuesta antes y después de abrirse el circuito | 1 |
| Consistencia eventual y orden | Copias locales con `secuencia` | Trabajar sin depender de Acceso | Entregar eventos en desorden: queda el estado más reciente. Ofertar una asignatura antes de que Concurso reciba su cambio de carrera: los administradores reciben el aviso | 2 |
| Consistencia fuerte | Transacciones de cada servicio | RN-04, RN-12, RN-13 | Dos solicitudes simultáneas: solo una se acepta | 3 a 6 |
| Réplicas y balanceo | Dos instancias de Concurso | Continuidad y RNF-020 | Terminar una instancia durante la carga y contar errores; comparar una con dos | 3 |
| Réplica de datos | Base del concurso | No perder el concurso si falla la base | Medir el retraso, detener la principal, consultar y promover | 5 |
| Procesamiento distribuido | Colas de documentos y cálculo | RNF-022: documentos en lote sin detener la aplicación | Procesar un lote con una y dos instancias; el resultado es el mismo y no hay duplicados | 5 |
| CAP y PACELC | Decisión por servicio (B1, sección 5) | Justificar qué puede retrasarse | Los escenarios anteriores | 5 |
| Trazas | Todos | Seguir un caso entre servicios (RNF-025) | Una traza desde la publicación hasta el aviso | 1 |
| Contenedores | Compose | Instalar igual en cualquier equipo (RNF-016) | Arranque desde un clon limpio con un comando | 1 |

### Conceptos que no se implementan

| Concepto | Motivo |
|---|---|
| Sagas y transacciones distribuidas | Ningún caso de uso escribe en dos servicios |
| gRPC y *sockets* | Solo dos llamadas entre servicios; HTTP basta |
| WebSocket | Ningún requisito pide tiempo real |
| Caché distribuida y Redis Cluster | Volumen pequeño y reglas inmutables en uso |
| Relojes de Lamport y orden total | Basta el orden por registro que da su único dueño |
| Kafka, Kubernetes, registro de servicios, configuración centralizada | Un equipo y pocas instancias |
| SGA simulado | La ERS excluye la integración (RES-01) |

Si la rúbrica exige alguno, se revisará (pregunta PA-01).
