# SGAC

Sistema de Gestión de Ayudantías de Cátedra de la Facultad de Ciencias de la Computación de la UTEQ.

## Ponerlo en marcha

Necesitas Docker Desktop encendido y los puertos 8443 y 8088 libres. Se cambian en `.env`.

```powershell
infra\preparar.ps1 -Demo
docker compose up -d --build --wait
```

Abre <https://localhost:8443>. El navegador avisa que el certificado no es de confianza porque se genera en tu equipo; en un servidor se instala uno válido con `infra\certificado.ps1`. La instalación y la operación en un servidor están en el [manual de despliegue](docs/MANUAL_DESPLIEGUE.md), y el uso, en el [manual de usuario](docs/MANUAL_USUARIO.md).

`preparar.ps1` crea `.env` con contraseñas aleatorias. Ahí están las del primer administrador (`SGAC_ADMIN_CORREO`, `SGAC_ADMIN_CLAVE`) y la de las cuentas ficticias (`SGAC_DEMO_CLAVE`). Sin `-Demo` el sistema empieza sin datos ficticios.

| Cuenta ficticia | Rol |
|---|---|
| marco.cedeno@uteq.edu.ec | Administrador |
| jorge.salazar@uteq.edu.ec | Coordinador de Software y docente |
| laura.paredes@uteq.edu.ec | Docente |
| alonso.murillo@uteq.edu.ec | Decano |
| gabriela.zambrano@uteq.edu.ec | Gestora normativa |
| maria.rios@uteq.edu.ec | Estudiante |

Para detenerlo, `docker compose down`. Los datos se conservan.

### Actualizar una instalación anterior

`preparar.ps1` agrega a `.env` las variables nuevas sin cambiar las que ya tienes. Los servicios nuevos empiezan sin cuentas, catálogos ni resultados: el administrador debe pedir una vez que se envíen de nuevo.

```powershell
infra\preparar.ps1
docker compose up -d --build --wait
infra\republicar.ps1
```

## Respaldo

`respaldar.ps1` copia las bases y los archivos sin detener el sistema. La copia debe quedar en otro equipo: indica una carpeta de red.

```powershell
infra\respaldar.ps1 -Destino \\servidor\respaldos
```

Para que se ejecute cada día a las 2:00, desde la carpeta del sistema y como administrador:

```powershell
schtasks /Create /TN "Respaldo del SGAC" /SC DAILY /ST 02:00 /TR "powershell -NoProfile -File '$PWD\infra\respaldar.ps1' -Destino \\servidor\respaldos"
```

`restaurar.ps1` reemplaza los datos actuales por los de una copia. En un equipo nuevo, ejecuta antes `infra\preparar.ps1` y `docker compose build`.

```powershell
infra\restaurar.ps1 -Copia \\servidor\respaldos\sgac-20261229-020000
infra\republicar.ps1
```

La copia tiene datos personales; limita quién puede leerla. No incluye `.env`, que se guarda aparte.

## Réplica de la base del concurso

Opcional. Recibe cada cambio al instante: si la base del concurso falla, se puede seguir consultando y casi no se pierden postulaciones.

```powershell
infra\replica.ps1 -Crear       # una vez; desde entonces arranca con el sistema
infra\replica.ps1 -Estado
infra\replica.ps1 -Promover    # si la base no se puede recuperar, la reemplaza por la réplica
```

En el mismo equipo no protege de la falla del equipo, y un dato borrado por error también se borra en ella. No reemplaza al respaldo.

## Alertas

Los administradores reciben un aviso cuando un servicio deja de responder, cuando la réplica no recibe los cambios o cuando un mensaje entre servicios no se pudo procesar. En el último caso, busca la causa en los registros y corrígela:

```powershell
docker compose exec rabbitmq rabbitmqctl list_queues name messages
docker compose logs --since 24h avisos concurso ayudantias | Select-String ERROR
```

Si faltan cuentas, catálogos o resultados, `infra\republicar.ps1` los envía de nuevo. Cuando esté resuelto, vacía la cola que se avisó:

```powershell
docker compose exec rabbitmq rabbitmqctl purge_queue sgac.avisos.descartes
```

## Partes

| Carpeta | Contenido |
|---|---|
| `backend/comun` | Seguridad, errores, eventos y auditoría que comparten los servicios |
| `backend/gateway` | Única entrada a la API: rutas, límites y *circuit breaker* |
| `backend/acceso` | Sesión, cuentas, roles y catálogos |
| `backend/concurso` | Reglamento, días no laborables, convocatorias, postulaciones, revisión, calificación, actas, resultados e historial. También vigila los demás servicios. Funciona con dos instancias |
| `backend/ayudantias` | Designación, planificación, actividades, horas, informes, terminación, certificados y reportes |
| `backend/avisos` | Avisos a los usuarios y su bandeja |
| `frontend` | Cliente web en Angular |
| `contratos` | Descripción de la API y ejemplos de los eventos. Las pruebas comprueban que el código los cumple |
| `infra` | Nginx, claves, usuarios de las bases y preparación del entorno |
| `docs` | [Arquitectura](docs/DIS-03_Arquitectura_v2.0.md), manuales y [guía de demostración](docs/DEMOSTRACION.md). En `docs/desarrollo`, el [informe final](docs/desarrollo/INFORME_FINAL.md), las decisiones y los [cambios](docs/desarrollo/CAMBIOS.md) |

## Pruebas

```powershell
cd backend; .\mvnw.cmd -T 2 verify          # Java 21; Docker encendido. La cobertura queda en backend\cobertura\target\reporte\index.html
cd frontend; npm ci; npm test               # Node 22. Con npm run cobertura, el detalle queda en frontend\coverage
pruebas\distribuidas\incremento-1.ps1       # con el sistema en marcha y datos ficticios
pruebas\distribuidas\incremento-2.ps1
pruebas\distribuidas\incremento-3.ps1
pruebas\distribuidas\incremento-4.ps1
pruebas\distribuidas\incremento-5.ps1
pruebas\distribuidas\incremento-6.ps1       # en un ambiente aparte: designaciones a la vez y con Concurso detenido
pruebas\distribuidas\incremento-7.ps1       # en un ambiente aparte: seguimiento con los demás servicios detenidos
pruebas\distribuidas\incremento-8.ps1       # en un ambiente aparte: inhabilitación, certificados en grupo y cambio de plantilla
pruebas\distribuidas\incremento-9.ps1       # en un ambiente aparte: reglamento nuevo, reportes e historial con un servicio detenido
pruebas\distribuidas\respaldo.ps1            # en un ambiente aparte: copia, borra y restaura
pruebas\distribuidas\replica.ps1             # en un ambiente aparte: detiene la base del concurso y promueve la réplica
pruebas\distribuidas\migraciones.ps1         # en una base temporal: revierte cada migración y la vuelve a aplicar
pruebas\extremo\extremo.ps1                 # en un ambiente aparte: recorridos en Chrome y Edge, con revisión de accesibilidad
```

`pruebas\distribuidas\demostracion.ps1` recorre las situaciones principales paso a paso, con el sistema en marcha.

`pruebas\carga\carga.ps1` mide las postulaciones con 350 cuentas ficticias en un ambiente aparte, que elimina al terminar. Detén antes el sistema con `docker compose stop`. `pruebas\carga\volumen.ps1` mide los listados con diez años de datos, también en un ambiente aparte. Los resultados están en [MEDICIONES](docs/desarrollo/MEDICIONES.md).

Si cambia la API, `.\mvnw.cmd -pl acceso,concurso,ayudantias,avisos -am verify "-Dcontratos.actualizar=true"` actualiza el contrato y `npm run tipos`, en `frontend`, sus tipos.

## Trazas

Con `SGAC_OBSERVABILIDAD=true` en `.env`:

```powershell
docker compose --profile observabilidad up -d
```

El panel queda en <http://localhost:3000> y usa cerca de 850 MB de memoria.

No hace falta el panel para seguir una solicitud: cada respuesta de la API trae su identificador en la cabecera `X-Traza` y todos los servicios lo escriben en sus registros.

```powershell
docker compose logs | Select-String <identificador>
```
