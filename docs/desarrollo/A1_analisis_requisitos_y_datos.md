# A1 · Análisis de requisitos, diseño y base de datos

**Proyecto:** SGAC, gestión y seguimiento de las ayudantías de cátedra (Facultad de Ciencias de la Computación, UTEQ)
**Fecha:** 24/12/2026 · **Estado:** análisis propio, sin revisión del tutor ni del docente

**Fuentes leídas** (carpeta `SGAC-FINAL/docs`): requisitos v1.2 (ERS, reglas RN, decisiones D1 a D21, restricciones y supuestos), DIS-01, DIS-03, documentos del rediseño y diseño de la base de datos v1.1 (BD-01 a BD-10).

> El encargo cita DIS-03 v1.0. La versión vigente es la **1.2** (24/12/2026), que ya registra el stack de la aplicación existente. Este análisis parte de la vigente.

## 1. Síntesis funcional

La versión 1 tiene 47 casos de uso y 56 requisitos funcionales (39 imprescindibles y 17 importantes). Otros 16 son de la versión 2 y quedan fuera.

| Subdominio | Paquete DIS-01 y módulo ERS | CU | RF | Entidades principales |
|---|---|---|---|---|
| Acceso y catálogos | Servicios comunes, Acceso y administración · M1, M2 | 01, 04 a 09 | 001 a 008, 053 | usuario, rol, usuario_rol, unidad, carrera, período, asignatura, docente, estudiante, responsable_asignatura |
| Avisos | Servicios comunes · M4 | 02, 03 | 018, 019 | aviso, evento |
| Configuración normativa | Configuración normativa · M10 | 10 a 12 | 050 a 052, 055 a 057 | version_normativa, requisito, tipo_documento, componente, rubro, rango, modalidad, cargo, causal, plantilla |
| Convocatoria y postulación | Convocatoria y postulación · M3, M4 | 13 a 22 | 009 a 017, 058, 059 | convocatoria, oferta, postulacion, documento, aval, verificacion |
| Selección | Selección por méritos y oposición · M5 | 23 a 30 | 020 a 026, 054, 060, 061 | comision, integrante, oposicion, calificacion, resultado, correccion |
| Designación y seguimiento | Designación y seguimiento · M6, M7 | 31 a 37 | 027 a 031, 036, 062 | ayudantia, asignacion_docente, sesion, actividad, evidencia |
| Informes, incidencias y cierre | Informes, incidencias y cierre · M8 | 38 a 44 | 032 a 035, 037 a 039, 063 | informe_labores, incumplimiento, terminacion, informe_final, certificado |
| Reportes y consultas | Reportes y consultas · M9 | 45 a 47 | 040 a 042 | Sin entidades propias; leen las anteriores |

## 2. RNF que condicionan la arquitectura

Las cifras de rendimiento, disponibilidad y recuperación son **metas provisionales** de la ERS, porque el servidor no se conoce (S13).

| Aspecto | RNF | Meta de la ERS | Consecuencia para la arquitectura |
|---|---|---|---|
| Acceso por rol y ámbito | 001, 019 | Cero accesos indebidos; un coordinador no obtiene ningún registro de otra carrera | La autorización se decide donde están los datos |
| Contraseñas | 002 | Derivación resistente a fuerza bruta | Argon2 |
| Auditoría | 003 | Usuario, fecha, valor anterior y nuevo; dos años desde el cierre | Se escribe en la misma transacción del cambio, no por un canal que pueda perderse |
| Datos personales | 004 | Mínimo necesario por rol | Cada componente recibe solo los datos que usa |
| Cifrado en tránsito | 005 | Todo por HTTPS | Terminación TLS en la entrada |
| Archivos | 006 | PDF, JPG, PNG hasta 5 MB, configurable | Comprobación del tipo real en el servidor |
| Reglas como datos | 007, 008 | Ningún valor del reglamento en el código | La versión normativa viaja con la convocatoria |
| Respuesta | 012 | p95 < 300 ms con 50 usuarios (estado de la postulación) | Consulta sin llamadas en cadena |
| Capacidad | 013 | 350 postulaciones; 100 usuarios; < 1 % de errores | El pico está en la inscripción, no en todo el sistema |
| Disponibilidad | 014 | 99 % durante la inscripción | La postulación no puede depender de componentes secundarios |
| Respaldo | 015 | Cada 24 h; restauración en 4 h | Respaldo de bases y archivos |
| Escalado | 020 | Dos instancias atienden 1,6 veces lo que una | Sin estado local |
| Segundo plano | 022 | Publicar con 350 postulantes responde en < 3 s | Trabajo asíncrono para avisos y documentos |
| Extensión | 018, 023 | Módulos que reaccionan a eventos; fuente académica desacoplada | Eventos con contrato |
| Monitoreo | 025 | Registros estructurados y alerta ante fallas repetidas | Observabilidad mínima desde el inicio |
| Migraciones | 026 | Versionadas y reversibles | Flyway y guiones de reversión |
| Usabilidad | 009 a 011, 024 | 360 px; WCAG 2.1 AA; dos últimas versiones de tres navegadores | Lo resuelve el cascarón del rediseño |

## 3. Análisis de la base de datos

El modelo v1.1 tiene 60 tablas en 6 esquemas, 119 claves foráneas (53 entre esquemas) y 102 disparadores. Se probó en local; **no consta validación del tutor**.

### 3.1 Agregados e invariantes de una sola transacción

| Agregado | Qué cambia junto | Invariantes que exigen consistencia fuerte |
|---|---|---|
| Cuenta | usuario, roles con ámbito, restablecimientos | Correo y cédula únicos; un solo ámbito por asignación |
| Versión normativa | requisitos, documentos, modelo, modalidades, cargos, causales | Una vigente por tipo y fecha (RN-25); no cambia si ya rige una convocatoria (RN-24) |
| Convocatoria | ofertas, calendario, bases, modificaciones | Se publica completa (RF-010) y queda ligada a una versión (RN-23) |
| Postulación | documentos, aval, verificaciones | Una por convocatoria (RN-04); no se admite sin requisitos cumplidos y aval (RF-015, RF-016) |
| Concurso de una asignatura | calificaciones, oposición, resultado, correcciones | No cierra con calificaciones incompletas; el orden y los ganadores se fijan juntos (RF-024); se publica solo con resolución (RN-12) |
| Ayudantía | asignación docente, sesiones, actividades, informes, terminación, certificado | Una activa por estudiante y período (RN-13); cupos; horas dentro del rango (RN-14); certificado solo con informe favorable y autorización (RN-20) |

La versión normativa en uso es **inmutable**, lo que la hace fácil de copiar: una copia nunca queda desactualizada.

### 3.2 Estados

Coinciden con la tabla de estados de la ERS, con estas particularidades:

| Registro | En la base | Diferencia |
|---|---|---|
| Convocatoria | BORRADOR, PUBLICADA, RESULTADOS_PUBLICADOS | «Inscripción cerrada» se deduce de la fecha en `v_etapa_convocatoria`; no se guarda |
| Postulación | Los diez estados de la ERS | Permite además ADMITIDA → DESISTIDA mientras no haya citación, como pide RF-059 (CT-07, por confirmar) |
| Oferta | ACTIVA, RETIRADA, CONSOLIDADA, DESIERTA | No está en la tabla de estados de la ERS; la necesitan RF-024 y RF-058 |
| Certificado | Sin columna de estado | «Sin autorizar», «Autorizado» y «Emitido» se deducen de la fila y de sus campos |

### 3.3 Dependencias entre esquemas

| Desde \ hacia | seguridad | academico | normativa | seleccion | soporte |
|---|---:|---:|---:|---:|---:|
| **seguridad** | – | 2 | | | |
| **academico** | 2 | – | | | |
| **normativa** | | | – | | 1 |
| **seleccion** | 7 | 6 | 7 | – | 5 |
| **ayudantia** | 3 | 6 | 3 | 1 | 6 |
| **soporte** | 3 | 1 | | | – |

Lectura:

- **Deben permanecer juntas** las tablas de `normativa` y `seleccion`: siete referencias y las validaciones de publicar, admitir y consolidar usan ambas. También `seguridad` y `academico`, que se referencian en los dos sentidos.
- **Candidata a separarse:** `ayudantia`. Solo una clave la une a `seleccion` (la postulación que la origina), y el paso entre ambas ocurre una vez por concurso, después de publicar.
- **Candidata a separarse:** `aviso`. Nadie espera su resultado.
- **Se usa en varias partes:** `archivo`, `resolucion`, `evento` y `auditoria` acompañan a cada operación y se escriben en su misma transacción.
- **Referencia común:** usuario, docente, estudiante, carrera y asignatura. Los demás los leen, pero solo los cambia el administrador.

Siete funciones de la base cruzan los límites candidatos: `academico.fn_proteger_asignatura`, `seleccion.fn_inhabilitado`, `seleccion.fn_validar_version` y las cuatro de `ayudantia` que consultan la postulación o la versión normativa (`fn_validar_ayudantia`, `fn_validar_cupo`, `fn_validar_terminacion`, `fn_validar_coherencia`).

### 3.4 Qué implicaría cada forma de distribuir los datos

| Alternativa | A favor | En contra |
|---|---|---|
| Base compartida | Conserva todo sin cambios | Los componentes se acoplan por las tablas; un cambio de esquema afecta a todos; no cumple «base propia por servicio» |
| Esquema por componente en una base | Conserva las claves foráneas; permisos por esquema | La base sigue siendo un punto único de fallo y de acoplamiento, y las reglas cruzadas invitan a saltarse los límites |
| Base por servicio | Aislamiento real de fallos, permisos y cambios | Las referencias que cruzan el límite dejan de comprobarse contra el original; hay copias que sincronizar y consistencia eventual |

La decisión está en [B1](B1_arquitectura.md) y [B1 · Diseño de datos](B1_diseno_datos.md).

### 3.5 Discrepancias con la ERS y DIS-01

| N.º | Hallazgo | Tratamiento propuesto |
|---|---|---|
| 1 | Cuatro tablas son solo de la versión 2: `grupo`, `inscripcion_grupo`, `asistencia` y `material_apoyo` (RF-044 a RF-046), igual que el estado PENDIENTE de la cuenta | Se crean con el modelo, sin código ni pantallas |
| 2 | RF-004 admite ámbito por **asignatura**; la base solo tiene unidad o carrera | El ámbito del docente se obtiene de `responsable_asignatura`, que cumple el criterio de aceptación |
| 3 | La comisión es por convocatoria, pero RN-11 pide al especialista «de la materia» (CT-26) | Pregunta PA-08. Se implementa por convocatoria, como dice RF-020 |
| 4 | `plantilla_documento` existe, pero su edición es de la versión 2 (RF-067) | Se carga como dato inicial; cumple RNF-027 sin pantalla |
| 5 | No hay tabla para sesiones ni tokens de renovación | La arquitectura propuesta no la necesita (ADR-004) |
| 6 | `evento` guarda un solo `procesado_en` | Sirve con un único consumidor; con varios hay que ajustarlo (B1 · Diseño de datos, cambio C-3) |

No se encontró ningún requisito de la versión 1 sin tabla ni consulta que lo cubra.

## 4. Flujos críticos

| Paso | Síncrono indispensable | Puede ser asíncrono |
|---|---|---|
| Publicar convocatoria (CU-13) | Comprobar que está completa, fijar la versión y cambiar el estado | – |
| Postular (CU-16) | Plazo, unicidad, inhabilitación, archivos y registro | – |
| Revisar, avalar y admitir (CU-20 a 22) | Decisión y auditoría | Aviso al estudiante |
| Citar a la oposición (CU-25) | Comprobar la anticipación mínima | Avisos |
| Calificar y consolidar (CU-24, 26, 27) | Cálculo, orden y cierre en una transacción | – |
| Generar el acta (CU-28) | – | PDF |
| Publicar resultados (CU-29) | Resolución y cambio de estado | Hasta 350 avisos; traslado del resultado a la designación |
| Designar (CU-31) | Ganadora, cupo, una activa por período, horas | – |
| Registrar y validar actividades (CU-34 a 36) | Tope de horas, solapamientos, decisión | – |
| Revisar informes (CU-39) | Decisión | Aviso |
| Terminar por pérdida (CU-41) | Causal, resolución y estado | Aviso; traslado de la inhabilitación a futuras postulaciones |
| Autorizar y emitir el certificado (CU-43, 44) | Informe favorable y autorización | PDF, sobre todo si son varios |

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#fff','primaryTextColor':'#000','primaryBorderColor':'#000','lineColor':'#000','clusterBkg':'#fff','clusterBorder':'#000','edgeLabelBackground':'#fff','actorBkg':'#fff','actorBorder':'#000','actorLineColor':'#000','signalColor':'#000','signalTextColor':'#000'}}}%%
flowchart TB
  subgraph S["Concurso"]
    direction LR
    A["Convocatoria<br/>publicada"] --> B["Postulación<br/>enviada"] --> C["Revisión, aval<br/>y admisión"] --> D["Comisión y<br/>calificación"] --> E["Consolidación"] --> F["Resolución y<br/>publicación"]
  end
  subgraph Y["Ayudantía"]
    direction LR
    G["Designación"] --> H["Planificación<br/>y actividades"] --> I["Informes"] --> J["Informe final y<br/>autorización"] --> K["Certificado"]
  end
  S -. "resultados publicados" .-> Y
```

El único punto donde el proceso cambia de responsable, de ritmo y de datos es el paso de la publicación a la designación. Es el límite natural entre componentes.

La auditoría **no** es candidata a ser asíncrona: RNF-003 exige registros completos y la base ya los escribe en la transacción.

## 5. Decisiones de DIS-03 frente a las nuevas condiciones

| Decisión | Situación |
|---|---|
| DA-01 Monolito modular | **Se revisa.** Aplicaciones Distribuidas pide servicios con base propia (A2, sección 5) |
| DA-02 Procesador de tareas y cola | Se mantiene la idea; cambia la pieza (Celery y Redis no aplican al stack Java) |
| DA-03 Aplicación sin estado | Vigente |
| DA-04 Reglas como datos versionados | Vigente |
| DA-05 Bandeja de eventos en la transacción | Vigente; pasa a comunicar también servicios |
| DA-06 Autorización por rol y ámbito | Vigente; se aplica en cada servicio |
| DA-07 Auditoría de solo inserción | Vigente; una por base |
| DA-08 Fuente de datos académicos manual | Vigente |
| DA-09 Plantillas como datos, HTML a PDF | Vigente; cambia la biblioteca |
| DA-10 Interfaz renderizada en el servidor | **Se reemplaza** por el cliente Angular, como ya preveía la propia decisión |
| DA-11 Contenedores y migraciones versionadas | Vigente |
| DA-12 Conservar el marco existente | Vigente; el análisis A3 responde el pendiente P-1 |
| DA-13 Sin componentes de investigación | Vigente |

De los pendientes de DIS-03, P-1 queda respondido (A3) y P-4 sigue abierto: no consta ningún acuerdo con el docente.
