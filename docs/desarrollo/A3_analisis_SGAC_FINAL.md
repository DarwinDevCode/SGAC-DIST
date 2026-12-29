# A3 · Análisis de SGAC-FINAL como referencia técnica

**Fecha:** 24/12/2026 · **Método:** lectura del código, sin ejecutarlo ni modificarlo. Lo que depende de la base de datos real se deduce del código.

SGAC-FINAL es una SPA con una API monolítica. Sirve como referencia de código, no como modelo de distribución ni como fuente de requisitos.

## 1. Stack y vigencia

| Pieza | Versión en SGAC-FINAL | Situación al 24/12/2026 |
|---|---|---|
| Spring Boot | 4.0.2 | El soporte abierto de la 4.0 termina el 31/12/2026. Vigentes: 4.1 y 4.2 |
| Java | 21 | Adecuada (LTS) |
| spring-security-messaging | 7.1.0-**M2** | Versión preliminar mezclada con un Boot estable |
| jjwt | 0.11.5 | Innecesaria: Spring Security ya firma y valida JWT |
| Angular | 21 | En soporte largo hasta junio de 2027 |
| Angular Material y PrimeNG | 21 | Dos bibliotecas de componentes a la vez, más estilos propios |
| PostgreSQL y Flyway | 68 migraciones | Falta la V1: la base **no puede reconstruirse** desde el repositorio |
| Cloudinary | 2.0.0 | Servicio externo con documentos personales |
| OpenPDF, Apache POI | 1.3.30, 5.2.5 | Reemplazables |

No hay contenedores, documentación OpenAPI, *health checks* ni métricas.

## 2. Backend

Son unas 28 700 líneas de Java: 40 controladores, 50 repositorios y 51 entidades.

- **Organización por capas técnicas** (`controller`, `service`, `repository`), con subcarpetas por tema solo en algunas. Un cambio de una función toca varias carpetas y no hay límites entre módulos.
- **Lógica repartida.** 69 clases usan consultas nativas o procedimientos, y 57 de las 68 migraciones crean funciones o procedimientos. El mismo flujo se decide a medias en Java y en SQL.
- **Errores.** `GlobalExceptionHandler` centraliza las respuestas, pero reconoce los errores de la base por un prefijo en el texto (`VALIDACION:`) y, ante una excepción no prevista, devuelve al cliente el mensaje interno.
- **Asincronía.** `ConvocatoriaNotificacionListener` reacciona después del *commit*. Es una buena idea, pero el aviso vive en memoria: si el proceso cae, se pierde.
- **Pruebas.** Una clase en el servidor (`AuthServiceTest`) y el archivo de ejemplo en el cliente.

**Qué implica para una arquitectura distribuida:** los procedimientos que leen varios esquemas suponen una sola base. No se pueden trasladar a servicios separados sin reescribirlos.

## 3. Frontend

- Angular *standalone* con carga diferida y organización por funcionalidad. `authInterceptor` concentra el token y el tratamiento de 401 y 403.
- El estado se maneja casi siempre con suscripciones manuales: 64 archivos usan `subscribe` y 12 usan señales.
- Las direcciones de la API (`http://localhost:8080`) están escritas en varios servicios.
- `build.log` (25/02/2026) registra una compilación fallida por tipos que no se exportan. No se comprobó si sigue ocurriendo.
- Hay rutas inexistentes en el menú, botones sin acción y componentes con datos fijos (detalle en `docs/rediseno/01_analisis_prototipo_anterior.md`, sección 6).

## 4. Seguridad

| Aspecto | Hallazgo |
|---|---|
| Inicio de sesión en dos pasos con rol activo | Buen patrón: un token previo de 5 minutos y otro definitivo con un solo rol |
| Clave del JWT | Compartida (HS256). Validar tokens en otro servicio obligaría a darle también la capacidad de emitirlos |
| Duración del token | 10 horas, sin renovación ni revocación, guardado en `localStorage` |
| Rol de PostgreSQL por rol activo | `DatabaseRoleAspect` ejecuta `SET ROLE` y no lo restablece. La conexión vuelve al *pool* con el rol anterior, y una operación sin rol lo heredaría |
| Contexto del usuario para la auditoría | Usa `set_config(…, false)`, que dura toda la conexión y no solo la transacción |
| Mensajes de acceso | «Usuario no encontrado», «Contraseña incorrecta» y «La cuenta está inactiva» revelan qué falló (contradice RF-001) |
| Rutas del cliente | Solo tres tienen guarda |
| Registros | Nivel TRACE en los parámetros de SQL: puede escribir datos personales en los *logs* |
| Credenciales | Hoy están en variables de entorno, pero la documentación del PFC (sección 22) indica que antes estuvieron expuestas en el repositorio |

> **Acción recomendada, fuera de este proyecto:** revocar las credenciales que estuvieron expuestas (base de datos, Cloudinary, correo y clave JWT). Quitarlas del código no las invalida, porque siguen en el historial. El repositorio también contiene respaldos de la base (`backups/*.dump`): conviene revisar si tienen datos reales. No se abrieron ni se copió ninguna credencial.

## 5. Conservar, adaptar o evitar

| Elemento | Decisión | Justificación |
|---|---|---|
| Java 21, Spring Boot, Angular y PostgreSQL | **Conservar** | Marcos maduros y conocidos; cumplen la regla de DIS-03 (sección 8.6). Se actualizan las versiones |
| Rol activo elegido al ingresar | **Conservar** | Coincide con el principio de mínimo privilegio |
| Flyway | **Conservar** | Con línea base completa, orden estricto y reversión |
| Interceptor HTTP y carga diferida | **Conservar** | Patrones correctos de Angular |
| Contraseñas derivadas (BCrypt) | **Adaptar** | A Argon2, como fija DIS-03 |
| JWT | **Adaptar** | Firma asimétrica, duración corta y renovación; sin jjwt |
| Contexto del usuario para la auditoría | **Adaptar** | El mismo mecanismo, limitado a la transacción. El modelo v1.1 ya lo espera (`sgac.id_usuario`) |
| Eventos después del *commit* | **Adaptar** | Pasan a una bandeja persistente |
| Manejador global de errores | **Adaptar** | Formato `application/problem+json` y sin mensajes internos |
| Reglas en la base de datos | **Adaptar** | La base protege invariantes; el flujo queda en Java |
| Generación de PDF | **Adaptar** | Desde plantillas HTML guardadas como datos (RNF-027) |
| Procedimientos con lógica de flujo | **Evitar** | Impiden separar datos y son difíciles de probar |
| `SET ROLE` por solicitud | **Evitar** | Riesgo de herencia de permisos; una cuenta técnica por servicio basta |
| Cloudinary | **Evitar** | Documentos personales en un tercero (RES-03, RNF-016); pendiente de confirmar (PA-05) |
| WebSocket y STOMP | **Evitar** | Ningún requisito pide tiempo real; la sala de oposición en vivo tampoco está en la ERS |
| Dos bibliotecas de componentes | **Evitar** | El cascarón ya tiene un sistema visual propio |
| Edición de estados, privilegios y respaldos desde la interfaz | **Evitar** | Fuera de alcance y riesgoso |
| Reglas R-01 a R-15 | **Evitar** | Contradicen la ERS |

**Decisiones de arquitectura que no se trasladan:** API única, base única con lógica en procedimientos, avisos en memoria y archivos en un servicio externo.

## 6. El cascarón del rediseño como base del frontend

`Frontend/cascaron-sgac` tiene 91 archivos TypeScript y unas 12 150 líneas, sin bibliotecas de componentes. Su última verificación (22/12/2026) recorrió 91 rutas sin enlaces rotos ni fallas de contraste.

| Parte | Se traslada | Observación |
|---|---|---|
| `ui/` (componentes), `marco/` (menús y guardas) y estilos | Sí | Reutilizables casi sin cambios |
| `paginas/` (52 archivos) | Sí, adaptadas | Todas leen la capa simulada; hay que conectarlas con servicios HTTP y tratar carga, error y vacío |
| `demo/` (unas 3 900 líneas) y `demostracion/` | No | Son datos y reglas simulados. Las 233 comprobaciones sirven como **guía de casos de prueba** para el servidor |

**Recomendación:** tomarlo como base, copiándolo al nuevo repositorio e integrando las pantallas en el incremento que les corresponda. Así no quedan pantallas con datos ficticios. SGAC-FINAL no se modifica.
