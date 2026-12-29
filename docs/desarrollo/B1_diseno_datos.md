# B1 · Diseño de datos para la arquitectura

**Fecha:** 24/12/2026, actualizado el 28/12/2026 · **Estado:** cambios C-1 a C-5 aprobados por el responsable del desarrollo el 25/12/2026. C-6 no se aprobó: se conserva la regla actual (sección 5). No consta la validación del tutor.
**Base:** modelo normalizado v1.1 (60 tablas, 119 claves foráneas).

## 1. Principio

El modelo **no se rediseña: se reparte**. Cada tabla tiene un solo servicio dueño, que es el único que la escribe. Cuando otro servicio la necesita, recibe por eventos una copia de solo lectura con las columnas que usa, **en el mismo esquema y con el mismo nombre**.

Esto tiene una ventaja práctica: las claves foráneas y las funciones del modelo siguen siendo válidas en cada base, porque encuentran la tabla donde la esperan. Solo cambia quién la llena.

## 2. Reparto

| Base | Tablas propias | Copias de solo lectura |
|---|---|---|
| **acceso** | `seguridad` (4) y `academico` (7) = **11** | Ninguna |
| **concurso** | `normativa` (14) y `seleccion` (15) = **29** | `usuario`, `rol`, `usuario_rol`; las 7 de `academico`; `ayudantia` y `terminacion` |
| **ayudantias** | `ayudantia` (15) = **15** | `usuario`, `rol`, `usuario_rol`; las 7 de `academico`; `version_normativa`, `modalidad`, `causal_terminacion` y `plantilla_documento`; `convocatoria`, `oferta`, `postulacion` y `resultado` |
| **avisos** | `aviso` = **1** | `usuario` (nombre, correo y estado) |

Las otras cuatro tablas de `soporte` acompañan a cada operación, por lo que se crean en cada base que las usa:

| Tabla | acceso | concurso | ayudantias | avisos |
|---|:-:|:-:|:-:|:-:|
| `evento` | ✓ | ✓ | ✓ | |
| `auditoria` | ✓ | ✓ | ✓ | |
| `archivo` | | ✓ | ✓ | |
| `resolucion` | | ✓ | ✓ | |

Total: 11 + 29 + 15 + 1 + 4 = 60 tablas del modelo.

**Datos personales.** Las copias no incluyen contraseñas. La cédula solo se copia donde un documento la necesita.

## 3. Referencias entre servicios

De las 119 claves foráneas, 89 quedan entre tablas del mismo dueño y **30 cruzan** un límite:

| Desde | Hacia | Claves | Se resuelve con |
|---|---|---:|---|
| Concurso (`seleccion`) | Acceso | 13 | Copia de usuarios y catálogos |
| Ayudantías (`ayudantia`) | Acceso | 9 | Copia de usuarios y catálogos |
| Ayudantías (`ayudantia`) | Concurso | 4 | Copia del resultado publicado y de sus condiciones |
| `soporte` de cada servicio | Acceso | 4 | Copia de usuarios y unidades |

En las 30, el valor sigue siendo el identificador entero del modelo y la clave foránea apunta a la **copia local**. La única que cambia de destino es `aviso` hacia el evento que lo originó (C-3), que no cuenta entre ellas porque ambas tablas son de `soporte`.

### Cómo se sincronizan

1. El dueño guarda el cambio y el evento con el **estado completo** del registro, no solo la diferencia.
2. El consumidor lo aplica si su `secuencia` es mayor que la guardada. Un evento repetido o atrasado no hace nada.
3. Si falta un registro, se pide a Acceso en ese momento (B1, sección 3).
4. Una orden de administración vuelve a publicar todo el estado del dueño. Sirve para la carga inicial, para restaurar un respaldo y para reparar una copia.

## 4. Cambios al modelo

| N.º | Cambio | Justificación |
|---|---|---|
| C-1 | Repartir los seis esquemas en cuatro bases | Base propia por servicio |
| C-2 | Agregar la columna `secuencia_origen` a cada copia | Aplicar los eventos en orden |
| C-3 | En `evento`: agregar `uid` (UUID) y considerar `procesado_en` como «publicado». En `aviso`: `id_evento` pasa a ser ese UUID | Los enteros de dos bases pueden coincidir; con varios consumidores, cada uno lleva su propio registro |
| C-4 | Tabla nueva `soporte.evento_recibido` (consumidor, `uid`, fecha) en cada base que consume eventos: concurso, ayudantías y avisos | Consumidores idempotentes |
| C-5 | `archivo`, `resolucion`, `evento` y `auditoria` existen en más de una base, con la misma estructura | Se escriben en la transacción de cada operación |
| ~~C-6~~ | **No aprobado.** Proponía impedir siempre el cambio de carrera de una asignatura | Se conserva la regla actual: solo se impide si la asignatura ya fue ofertada (sección 5) |

La normalización no se altera: las copias son datos derivados con un dueño identificado. Una misma resolución podría registrarse en Concurso y en Ayudantías; son actos distintos del proceso y cada uno conserva su referencia.

**Funciones que cruzaban límites.** De las siete de A1, `fn_proteger_asignatura` es la única que no se instala en ninguna base: su regla pasa al servicio Acceso, que consulta a Concurso (sección 5). Las demás funcionan sobre las copias; se comprobará con las pruebas del modelo, ejecutadas en cada base. `fn_inhabilitado` necesita que `ayudantia.terminada` traiga el tipo de causal, la fecha y la postulación.

## 5. Cambio de carrera de una asignatura

**Regla que se conserva (RF-007 en el modelo v1.1):** una asignatura no cambia de carrera si existe alguna oferta suya. Cuentan las de convocatorias en borrador y también las retiradas de convocatorias publicadas, como hoy. Si no tiene ofertas, el cambio se permite.

Las ofertas son de Concurso y las asignaturas, de Acceso. Por eso, **solo cuando se cambia la carrera**, Acceso pregunta a Concurso antes de guardar:

1. Acceso llama a `GET /interno/asignaturas/{id}/ofertas` con el token del administrador. Usa los mismos 2 s de espera y el mismo *circuit breaker* que la otra llamada entre servicios (B1, sección 3).
2. Concurso responde si existe alguna fila en `seleccion.oferta` para esa asignatura, sin filtrar por estado. Consulta su base principal, no la réplica, que puede estar atrasada.
3. Acceso decide:

| Respuesta de Concurso | Resultado | Mensaje |
|---|---|---|
| Tiene ofertas | Se rechaza (409) | El actual, tratando de tú: «RF-007: la asignatura ya fue ofertada; desactívala y registra una nueva en la otra carrera» |
| No tiene ofertas | Se guarda el cambio | – |
| No responde, da error o el circuito está abierto | Se rechaza (503) | «No se pudo comprobar si la asignatura tiene ofertas. Inténtalo más tarde.» |

La consulta se hace antes de abrir la transacción, para no retener una conexión mientras se espera. El resto de los datos de la asignatura se edita sin consultar a Concurso.

**Caso límite.** La comprobación y el cambio ocurren en bases distintas. Si alguien oferta la asignatura después de la consulta y antes de que Concurso reciba `catalogo.actualizado`, la oferta se registra con la carrera anterior. Suele ser cuestión de segundos, o más si RabbitMQ está caído, y exige que ambas acciones coincidan sobre la misma asignatura. El modelo no vuelve a comprobar la carrera al publicar, así que Concurso lo detecta al recibir el cambio:

1. Si `catalogo.actualizado` trae otra carrera para una asignatura que ya tiene ofertas, Concurso aplica el cambio en su copia y, en la misma transacción, guarda un evento `oferta.carrera-anterior` por cada oferta. **No deshace nada.**
2. Avisos lo entrega a los administradores, que Concurso obtiene de su copia de roles. Indica la asignatura, la convocatoria y la carrera anterior: «La asignatura {asignatura} cambió de carrera, pero su oferta en la convocatoria {convocatoria} quedó con la carrera anterior ({carrera}). Revisa la oferta con el coordinador.»
3. La corrección es manual: se borra la oferta si la convocatoria sigue en borrador o se retira, con su motivo, si ya se publicó (RF-058).

Registrar una oferta y aplicar el cambio de carrera bloquean la misma fila de la copia de `asignatura`. Así, si coinciden en el mismo instante, o la oferta ya ve la carrera nueva o el aviso se genera. Un evento repetido, o una nueva publicación del estado que no cambie la carrera, no genera avisos.

## 6. Reglas en la base y en el servicio

- La base **protege invariantes**: unicidad, estados, topes y auditoría. Es la última defensa, también frente a un error del código. La excepción es la regla de la sección 5, porque la base de Acceso no contiene las ofertas.
- El servicio **conduce el caso de uso**: permisos, orden de los pasos y mensajes.
- Las funciones que listan faltantes (`fn_errores_admision`, `fn_errores_version`, `fn_errores_cierre`) se consultan desde el servicio, para no escribir la misma regla dos veces.

## 7. Migraciones y datos

- Flyway en cada servicio, con su propio historial. `V1` crea las tablas propias y las copias; `V2` carga los datos iniciales.
- Cada migración lleva su guion de reversión, que se prueba en una base temporal (RNF-026). La edición libre de Flyway no ejecuta reversiones, así que se aplican a mano.
- **Datos iniciales** (de `BD-07_Datos_iniciales.sql`): roles, tipos de actividad, versión normativa vigente y plantillas. Permiten convocar desde el incremento 2, antes de construir la pantalla de configuración.
- **Datos de demostración:** personas y casos ficticios, solo con el perfil `demo`. Nunca se cargan en producción.

## 8. Réplica y respaldo

- **Réplica:** la base del concurso tiene una copia en flujo asíncrona. Atiende consultas que toleran un pequeño retraso y permite recuperarse promoviéndola a mano. Podrían perderse las últimas transacciones no replicadas; es el precio de no detener las escrituras si la réplica falla.
- **Respaldo (RNF-015):** copia diaria de las cuatro bases y de los volúmenes de archivos, fuera del servidor. Como las copias no son simultáneas, después de restaurar se ejecuta la nueva publicación del estado (sección 3).
