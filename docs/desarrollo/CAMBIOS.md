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
| 28/12/2026 | El responsable acepta la dependencia `bcprov` | Revisión del incremento 1 | ADR-010 |
| 28/12/2026 | **Riesgo aceptado:** no se comprueba que el correo sea de quien se registra | Exige un servicio de correo que no está autorizado (S10) y RF-002 no lo pide. Alguien podría registrar el correo de otra persona; el administrador puede corregirlo. La cuenta ya admite el estado Pendiente, que no permite ingresar: cuando haya correo, bastará con crearlas así | PA-04, B1 §6 |
| 28/12/2026 | **Regla propuesta, por confirmar con el tutor:** dos períodos académicos no se cruzan en sus fechas | La ERS no lo dice. Con períodos cruzados no se sabría a cuál pertenece una fecha | DIS-01 CU-07, BD-07 (Acceso, migración V3) |
| 28/12/2026 | Contraseña: de 8 a 128 caracteres; no puede contener la cédula ni la parte del correo anterior a la arroba | Mínimo confirmado por el responsable. Son los primeros datos que probaría quien conoce a la persona | PA-12 |
| 28/12/2026 | **OP-7 resuelta:** la interfaz usa el verde institucional y Open Sans, como el cascarón y DIS-04 v3.0, no el azul e IBM Plex Sans de DIS-02 | Los colores se midieron el 22/12/2026 en el sitio web de la UTEQ (`#025A27`, `#008B3A`, `#ECB932`). No se encontró un manual de marca; falta que el tutor lo confirme | DIS-02 OP-7, DIS-04 §2 |
| 28/12/2026 | En la base de Concurso, las copias de Acceso no tienen claves foráneas ni unicidad entre ellas | Los eventos pueden llegar en otro orden: una asignatura antes que su carrera. Las tablas propias sí apuntan a las copias | BD-07 (Concurso, migración V1) |
| 28/12/2026 | ~~Una convocatoria se puede publicar aunque la inscripción empiece ese mismo día o antes~~ **Corregida por RN-01:** la inscripción no empieza antes de publicar la convocatoria y dura exactamente los días laborables que fija la versión normativa (`dias_inscripcion`), sin contar los no laborables. Alargarla solo será posible después de publicar, con la prórroga de RF-058 (I4) | La anotación anterior decía que la ERS solo exige que el fin no sea anterior al inicio. Era una lectura incompleta: RN-01 (Art. 12) fija la duración. Corrección del responsable en la revisión del incremento 2 | DIS-01 CU-13 |
| 28/12/2026 | La lista de convocatorias no se pagina. Las de postulaciones (I3 e I4) se paginan en el servidor desde el principio | Hay pocas convocatorias por período; las postulaciones pueden ser cientos | B1 §4 |
| 28/12/2026 | «Documento de aprobación», que estaba en el cascarón, no se incluye al preparar la convocatoria | No consta en la ERS ni en el modelo de datos | DIS-04 |
| 29/12/2026 | Si no se puede conectar con una instancia de Concurso, el *gateway* pasa la solicitud a la otra, sea una consulta o un envío. Si la conexión se corta después, solo repite las consultas | Sin conexión, la solicitud no llegó a ninguna parte y repetirla no duplica nada. Con la conexión ya establecida, un envío pudo haberse registrado | ADR-006, B1 §8 |
| 29/12/2026 | El *gateway* encuentra las instancias de Concurso por el DNS de Docker, sin un registro de servicios | Agregar o quitar una instancia no requiere cambiar la configuración ni otra pieza que mantener | ADR-006 |
| 29/12/2026 | El *gateway* envía cada solicitud a la instancia con menos solicitudes en curso, y las conexiones cortadas no cuentan para abrir el circuito | La prueba de carga mostró que los turnos iguales acumulan las solicitudes en la más lenta, y que la caída de una instancia dejaba sin servicio a la otra. Los resultados están en [MEDICIONES](MEDICIONES.md) | ADR-006, B1 §8 |
| 29/12/2026 | El respaldo copia las bases en este orden: Avisos, Concurso y Acceso; al final, los archivos. Al restaurar se vacían las colas | Acceso numera los eventos: si su copia fuera anterior a las demás, los cambios que envíe después se tomarían por antiguos. Los eventos en cola son posteriores a la copia | B1, diseño de datos (respaldo) |
| 29/12/2026 | Los documentos que pide la postulación y sus formatos salen de la versión normativa. Si la modalidad es de práctica laboral se registra así aunque el estudiante no lo marque | RN-26 y Art. 15 b). Evita que falten requisitos por un descuido | DIS-01 CU-16 |
| 29/12/2026 | La vigilancia de los servicios y de las colas de descartes la hace Concurso, no Avisos. Avisos solo entrega la alerta | Hay que saber quiénes son administradores y solo Concurso copia los roles; en Avisos haría falta una tabla que no está entre los cambios aprobados (C-1 a C-5). Si el caído es Concurso, no hay alerta: queda el estado del contenedor | B1 §8 |
| 29/12/2026 | El mismo problema se alerta como máximo una vez cada 24 horas | Un servicio inestable llenaría la bandeja del administrador | B1 §8 |
| 29/12/2026 | No admitir una postulación solo exige el motivo. Admitirla exige que no queden documentos sin revisar, el aval favorable y los requisitos obligatorios cumplidos. Un documento observado no la impide por sí solo: decide el coordinador al verificar el requisito | CU-22 no pide completar la revisión para rechazar | DIS-01 CU-22 |
| 29/12/2026 | El docente puede cambiar su aval mientras la postulación no se haya decidido | La ERS no lo impide. El cambio queda en la auditoría | DIS-01 CU-21 |
| 29/12/2026 | Desistir también genera un aviso | RF-018 pide avisar cada cambio de estado, y así queda constancia para el estudiante | DIS-01 CU-19 |
| 29/12/2026 | Una prórroga puede reabrir una inscripción ya cerrada, siempre antes de la fecha prevista de la oposición | RF-058 no lo limita | DIS-01 CU-14 |
| 29/12/2026 | Corregir una convocatoria publicada alcanza la fecha de la oposición, los cupos y el calendario | Son los datos que cambian sin alterar lo que cada postulante ya presentó. Lo demás se resuelve retirando la asignatura | DIS-01 CU-14 |
| 29/12/2026 | «Anulada» no es un estado nuevo: es una convocatoria con todas sus asignaturas retiradas | El modelo de datos no tiene ese estado y RF-058 describe retiros | BD-07 |
| 29/12/2026 | La comisión puede guardarse incompleta y corregirse hasta la primera calificación o el primer reemplazo. Los candidatos son autoridades y docentes de la Facultad | La designación suele llegar por partes; desde que alguien califica, un cambio debe quedar como reemplazo con su resolución | DIS-01 CU-23 |
| 29/12/2026 | Un promedio menor que 7,10 aporta 0 puntos en méritos. Pendiente de confirmar | La tabla del reglamento empieza en 7,10 y no dice qué pasa debajo | DIS-01 CU-24 |
| 29/12/2026 | Los méritos tienen una calificación única que cualquier integrante puede corregir hasta el cierre. La oposición se califica después de su fecha y la califica cada integrante | Así lo distingue el modo de calificación de cada componente | DIS-01 CU-24 y CU-26 |
| 29/12/2026 | La citación se hace cuando termina la inscripción y en el orden en que se inscribieron. Quien ya estaba citado sin cambios no recibe otro aviso | RF-023; citar antes obligaría a cambiar el orden | DIS-01 CU-25 |
| 29/12/2026 | Los empates por debajo del puntaje mínimo no piden criterio y conservan el orden de inscripción | No deciden a ningún ganador | DIS-01 CU-27 |
| 29/12/2026 | El acta se pide sola al cerrar cada asignatura. Volver a generarla reemplaza a la anterior y muestra a los integrantes vigentes. El formato de la plantilla es propio y está pendiente de confirmar con la Facultad | RF-025. La cola se llama `sgac.concurso.documentos` | B1 §6, DIS-01 CU-28 |
| 29/12/2026 | `openhtmltopdf` 1.5.8 en lugar de 1.4.1 | Es la versión que se comprobó con Java 21 | ADR-010 |
| 29/12/2026 | Los resultados publicados no se deshacen. El aviso de resultados llega a quien terminó el concurso; quien no se presentó ya fue avisado. El estudiante ve su puntaje por componente | RF-026 y RNF-004: solo ve los suyos | DIS-01 CU-29 |
| 29/12/2026 | La comprobación de los demás servicios está en Concurso y no en Avisos. Un mismo problema se alerta una vez cada 24 horas | Concurso tiene dos instancias: puede avisar aunque Avisos esté caído. Aprobada por el responsable del proyecto el 29/12/2026 | B1 §9 |
| 29/12/2026 | Las copias de cuentas y catálogos pasan al módulo común | Concurso y Ayudantías necesitan las mismas. Avisos conserva la suya, más pequeña | B1_diseno_datos §4 |
| 29/12/2026 | Los resultados viajan completos en un evento, con las condiciones de la versión normativa | Ayudantías puede designar aunque Concurso no responda (ADR-005) | B1_diseno_datos |
| 29/12/2026 | Un evento espera mientras la base de quien lo recibe no admita cambios, en lugar de pasar a los descartes | Una base detenida unos minutos dejaba cambios por recuperar a mano | ADR-004 |
| 29/12/2026 | Con la base del concurso caída se consulta en la réplica. Al promoverla, sus datos pasan al lugar de la base principal y los anteriores se conservan aparte | Las direcciones no cambian y la base anterior no puede volver a escribir: habría dos versiones de los datos | ADR-008, B1 §8 |
| 29/12/2026 | Una calificación ya cerrada la corrige la comisión: los méritos cualquier integrante y la oposición solo quien la puso. Antes de confirmar se revisa el nuevo orden de mérito. Si los resultados ya se publicaron hace falta la resolución, y el aviso llega solo a quienes les cambió el puesto, el puntaje o el resultado | RF-061 y RN-27 | DIS-01 CU-30 |
| 29/12/2026 | La verificación de los requisitos y la admisión ya cerradas las corrige el coordinador, con motivo y, si los resultados se publicaron, con la resolución. Se conserva el valor anterior y se avisa al estudiante si cambia su estado. Quien deja de estar admitido sale del orden de mérito y los demás suben | RF-061 incluye «una verificación» y DIS-01 (OM-6) asigna CU-30 al coordinador y a la comisión. Reemplaza lo anotado antes, que decía que la ERS no lo definía | DIS-01 CU-30 |
| 29/12/2026 | Una postulación con el concurso cerrado puede pasar a «No admitida» (migración V4: solo cambia los pasos permitidos entre estados, no las tablas) | Sin ese paso la corrección anterior no puede guardarse | BD-07 |
| 29/12/2026 | Las notas de oposición de un integrante reemplazado las corrige quien ocupa ahora su cargo, con motivo. Se conserva quién las puso. Pendiente de confirmar con el tutor | Si no, nadie podría corregirlas | DIS-01 CU-30 |
| 29/12/2026 | La inscripción no se prorroga cuando el concurso de alguna asignatura ya terminó ni cuando ya hay alguien citado | Se admitirían postulantes a una convocatoria que ya tiene ganadores, o se alteraría el orden de las citaciones (RF-023) | DIS-01 CU-14 |
| 29/12/2026 | El nuevo cierre de la inscripción deja al menos los días de la citación antes de la oposición prevista (7 en la versión vigente) | La citación se hace al cerrar la inscripción y con esa anticipación (RF-023) | DIS-01 CU-14 |
| 29/12/2026 | El historial del estudiante muestra el resultado con la fecha en que se publicó. Lo que la comisión cambió antes queda solo en la auditoría | RF-026: el resultado se conoce al publicarse | DIS-01 CU-29 |
| 29/12/2026 | El período de la ayudantía es el de la convocatoria: se muestra, no se elige. La fecha de inicio está dentro de ese período y se propone la de hoy | RF-027 pide el período; elegir otro contradiría lo que se convocó | DIS-01 CU-31 |
| 29/12/2026 | El docente responsable se elige entre los docentes activos de la Facultad y se propone el de la asignatura. Solo se ofrecen las modalidades cuyos requisitos se verificaron | La ERS no limita quién puede serlo; RN-03 exige requisitos distintos para la práctica laboral | DIS-01 CU-31 |
| 29/12/2026 | El nuevo docente empieza después de la fecha en que empezó el actual, incluso en una fecha futura. El motivo del cambio lo ve solo el coordinador | El modelo de datos no admite dos responsables el mismo día; el motivo puede ser personal | DIS-01 CU-33 |
| 29/12/2026 | La designación no genera un aviso | RF-018 y RF-026 no lo piden (OM-7); el estudiante la ve en «Mis ayudantías» | DIS-01 CU-31 |
| 29/12/2026 | Si el resultado se corrige después de designar, la ayudantía no se termina sola: se indica al coordinador. El nuevo ganador puede designarse cuando haya un cupo libre. Pendiente de confirmar con el tutor | La ERS no dice qué pasa en ese caso y terminarla quitaría horas ya cumplidas | DIS-01 CU-30 y CU-31 |
| 29/12/2026 | Planificación: se guarda la semana completa, también las pasadas. Las horas de la semana no superan las asignadas. Una actividad planificada que ya se registró no cambia | RF-028 pide planificar por semana y no fija plazo. Guardar completa evita semanas a medias | — |
| 29/12/2026 | Actividades: la evidencia es opcional (PDF, JPG o PNG, 5 MB, hasta 5 por actividad; se configura). No se borran. ~~El docente puede observar una ya aprobada~~ **Corregido el 30/12/2026:** una actividad aprobada ya no cambia | RF-029 no exige evidencia ni indica formatos. El paso de Aprobada a Observada no está en la tabla de estados de la ERS y reducía horas validadas (RN-21). Corrección del responsable | — |
| 29/12/2026 | Informe de labores: se envía cuando termina el período, según la periodicidad de la versión normativa. Incluye todas las actividades aprobadas del período, también las que se aprueban mientras espera revisión. Resumen y novedades van en un solo texto | RF-032: lista exactamente las actividades aprobadas | — |
| 29/12/2026 | Aviso al ayudante solo cuando se revisa el informe (evento `informe.revisado`), no por cada actividad | RF-018 solo menciona el informe | B1 §eventos |
| 29/12/2026 | Al cambiar de docente, lo pendiente de revisión pasa al nuevo y el anterior deja de ver la ayudantía | RNF-019: cada docente accede a sus ayudantes actuales | — |
| 29/12/2026 | Ayudantías guarda sus evidencias en su propio volumen y entran en el respaldo | Cada servicio es dueño de sus archivos, igual que de su base | — |
| 30/12/2026 | Incumplimientos: los registra el docente y no se borran. Al superar el umbral del reglamento se indica la causal; la pérdida la decide el coordinador. El ayudante ve los suyos | RF-034 y RF-035 separan el registro de la decisión. Que el ayudante los vea queda pendiente de confirmar con el tutor | DIS-01 CU-40 |
| 30/12/2026 | Terminación: la causa sale de la versión normativa. La pérdida exige resolución; la finalización admite un archivo de respaldo. La fecha no puede ser anterior a la última actividad aprobada y no se deshace | RF-035 y RF-063. Una fecha anterior quitaría horas ya validadas | DIS-01 CU-41 |
| 30/12/2026 | Reemplazo: ~~el coordinador elige entre quienes alcanzaron el mínimo~~ **Corregido por RN-17:** se sigue el orden de la calificación final y solo se puede designar al primer candidato disponible. Si no acepta o no puede, el coordinador registra el motivo, con un documento si existe, y le toca al siguiente. Empieza el día siguiente a la terminación | La anotación anterior decía que RF-036 no obliga a seguir el orden. RN-17 (Art. 32) sí lo exige. Corrección del responsable en la revisión de los incrementos 6 a 9 | DIS-01 CU-32 |
| 30/12/2026 | Informe final: se registra después del último día del período o de la finalización anticipada, y cierra la ayudantía. Se corrige hasta que el Decano autoriza el certificado. Quien perdió la ayudantía no lo lleva. Pendiente de confirmar esto último con el tutor | RF-037 y RN-20 | DIS-01 CU-42 |
| 30/12/2026 | El Decano autoriza varios certificados a la vez, hasta 100, todos o ninguno. La resolución es opcional | RF-038. Cada autorización se guarda y se audita por separado (OM-9) | DIS-01 CU-43 |
| 30/12/2026 | El certificado se genera cuando el ayudante lo pide por primera vez y desde entonces es siempre el mismo. No pasa por la cola de documentos. Las horas quedan fijas y ya no se aprueban ni se observan actividades | Es un solo documento y tarda menos de un segundo: la cola se justifica en los lotes. RF-039 | B1 §documentos |
| 30/12/2026 | Las plantillas se administran en Concurso y un disparador de su base publica cada cambio (evento `plantilla.actualizada`). Ayudantías guarda su copia | RNF-027: la plantilla es un dato y cambiarla no debe exigir otro paso | B1 §eventos |
| 30/12/2026 | Eventos nuevos `incumplimiento.registrado` y `ayudantia.terminada`. Concurso usa el segundo para inhabilitar a quien perdió una ayudantía | RF-018, RN-05 | B1 §eventos |
| 30/12/2026 | El Decano ve las ayudantías de su facultad y su cierre, sin las actividades | RNF-019: lo que necesita para autorizar | DIS-01 CU-43 |
| 30/12/2026 | Un reglamento se edita completo y se guarda de una vez, pero solo se escriben las partes que cambiaron. Si otra persona lo guardó antes, se rechaza | RF-051, RF-052. La auditoría muestra solo lo que cambió | DIS-01 CU-10 |
| 30/12/2026 | Lo que falta para activar un reglamento no impide guardar el borrador: se muestra como pendiente y bloquea la activación | RN-26. Una reforma se prepara en varias sesiones | DIS-01 CU-10 |
| 30/12/2026 | Al activar una versión, la que regía se cierra ese mismo día. Puede activarse con una fecha futura; no con una anterior a hoy si otra ya regía | RN-25 | DIS-01 CU-11 |
| 30/12/2026 | Un día no laborable se puede corregir o eliminar. Solo cambia los plazos que se calculen después | RF-057. Las fechas publicadas se cambian con una prórroga | DIS-01 CU-12 |
| 30/12/2026 | Los reportes de horas y de resultados se generan al pedirlos y no se guardan. Sus formatos son plantillas, como el certificado | RF-040, RF-041, RNF-027 | B1 §documentos |
| 30/12/2026 | El Decano consulta las convocatorias publicadas de su facultad, sin modificarlas | RF-041: necesita llegar al reporte de resultados aunque no integre la comisión | DIS-01 CU-46 |
| 30/12/2026 | El historial del estudiante se pide a Concurso y a Ayudantías por separado y la pantalla lo ordena. Si un servicio no responde, se muestra la parte del otro y se indica | RF-042, RNF-014 | B1 §consultas |
| 30/12/2026 | El coordinador ve en el historial solo lo de su carrera, y el Decano lo de su facultad | RNF-019 | DIS-01 CU-47 |
| 30/12/2026 | Las disposiciones transitorias no se registran en el sistema: el modelo no tiene dónde guardarlas. Una reforma nunca alcanza a una convocatoria publicada | RN-23, segunda parte. Agregarlas cambia el modelo de datos; está como pregunta | RN-23 |
| 30/12/2026 | Un candidato que ya tiene el máximo de ayudantías del período no está disponible: el sistema pasa al siguiente sin que haya que registrarlo. Quien no acepta conserva su lugar para otro cupo que quede libre después | RN-13 y RN-17. El rechazo es de ese cupo, no de los siguientes | DIS-01 CU-32 |
| 30/12/2026 | El registro de que un candidato no acepta se puede deshacer mientras el cupo siga libre. Ambos pasos quedan en la auditoría | Un registro equivocado le quitaría su turno a un estudiante | DIS-01 CU-32 |
| 30/12/2026 | **Cambio C-6 del modelo de datos:** tabla `candidato_descartado` en Ayudantías, con el motivo, el documento y quién lo registró (migración V3) | El modelo no tenía dónde guardarlo (BD-10 lo señalaba). Lo exige la corrección anterior | BD-07 |
| 30/12/2026 | Se agregan JaCoCo (cobertura del servidor) y Playwright con axe-core (recorridos en el navegador), solo para las pruebas | Aprobadas por el responsable. No llegan al sistema instalado | ADR-010 |
| 30/12/2026 | Los guiones de reversión de la primera migración de Concurso y Ayudantías también quitan la extensión `btree_gist` | RNF-026. La comprobación mostró que quedaba instalada | — |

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

## Preguntas para el tutor

No detienen el desarrollo. Mientras no haya respuesta, se aplica lo indicado.

| Pregunta | Mientras tanto |
|---|---|
| ¿Debe comprobarse el correo de quien se registra? Haría falta un servicio de envío autorizado (S10) | No se comprueba |
| ¿Dos períodos académicos pueden cruzarse en sus fechas? | No se permite |
| ¿Quien tiene un promedio menor que 7,10 recibe 0 puntos en ese rubro de méritos? La tabla del reglamento empieza en 7,10 | Recibe 0 puntos |
| ¿Qué formato debe tener el acta de calificación? | Se usa un formato propio |
| ¿Quién corrige las notas de oposición de un integrante de la comisión que fue reemplazado? | Quien ocupa ahora su cargo, con motivo |
| Si la comisión ya cerró una asignatura, ¿se puede admitir a alguien que no había sido admitido? No tiene méritos ni oposición calificados | No se puede. Sí se puede corregir su verificación |
| ¿El ayudante puede ver los incumplimientos que registra su docente? | Los ve |
| ¿Cómo se corrige una actividad aprobada por error? | No se corrige: lo aprobado es definitivo |
| Quien perdió la ayudantía, ¿lleva informe final y puede certificar las horas validadas hasta ese día? | No lleva informe final ni certificado |
| ¿Qué formato debe tener el certificado y quién lo firma? | Se usa un formato propio con un código; no lleva firma |
| Si después de designar a un ayudante se corrige el resultado y deja de ser ganador, ¿qué pasa con su ayudantía? | Sigue activa y se le indica al coordinador |
| ¿Se aprueban los colores del sitio web de la UTEQ y Open Sans para la interfaz? | Se usan |
| ¿Cuáles son el número, la fecha y la vigencia de la resolución que aprueba el reglamento? Sin ellos no puede activarse (RN-26) ni publicarse una convocatoria | Queda en borrador. Con datos ficticios se activa con una resolución de demostración |
| ¿Hace falta aplicar una reforma a convocatorias ya publicadas por una disposición transitoria (RN-23)? El modelo de datos no lo contempla | Cada convocatoria conserva su reglamento hasta el cierre |
| Si se activa por error un reglamento con fecha futura, ¿quién puede anularlo? El modelo no permite volver a borrador (RN-24) | Se activa otra versión que lo corrija |
