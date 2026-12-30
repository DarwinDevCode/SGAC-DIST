# Manual de despliegue y operación

Para la persona que instala y mantiene el SGAC en el servidor. Los comandos se ejecutan en PowerShell desde la carpeta del sistema.

## Qué necesita

| | Mínimo |
|---|---|
| Memoria para los contenedores | 4 GB. En uso normal ocupan cerca de 2 GB |
| Procesador | 4 núcleos |
| Disco | 20 GB, más los documentos: hasta unos 7 GB por cada 350 postulaciones con todos los archivos en su tamaño máximo |
| Programas | Docker con Compose v2, Git y PowerShell |
| Red | Un puerto HTTPS abierto a los usuarios. Los servicios y las bases no publican ninguno |

Los guiones se probaron en Windows 11 con PowerShell 5.1 y Docker Desktop. En un servidor Linux funcionan los mismos contenedores, pero los guiones necesitan PowerShell 7 y **no se han probado ahí**.

## Instalar

```powershell
git clone https://github.com/DarwinDevCode/SGAC-DIST.git sgac
cd sgac
infra\preparar.ps1
```

`preparar.ps1` crea `.env` con contraseñas aleatorias. Antes de seguir, revisa en ese archivo:

| Variable | Valor en el servidor |
|---|---|
| `PUERTO_HTTPS`, `PUERTO_HTTP` | 443 y 80 |
| `SGAC_ADMIN_CORREO`, `SGAC_ADMIN_CEDULA` | Los del primer administrador |
| `SGAC_DOMINIO_CORREO` | `uteq.edu.ec` |
| `SGAC_PERFILES` | **Vacío.** `demo` crea cuentas ficticias con una contraseña común y nunca debe usarse con datos reales |

```powershell
docker compose up -d --build --wait
```

El administrador ingresa con la contraseña `SGAC_ADMIN_CLAVE` de `.env` y el sistema le pide cambiarla. El [manual de usuario](MANUAL_USUARIO.md#administrador) indica en qué orden cargar los datos.

**El reglamento queda en borrador.** Para activarlo, la gestora normativa registra el número y la fecha de la resolución que lo aprueba. Sin ese dato no se publica ninguna convocatoria.

### Certificado HTTPS

El sistema crea uno de prueba que los navegadores no reconocen. Pide a la Universidad uno para el nombre del servidor y ponlo en una carpeta como `servidor.crt` (con su cadena) y `servidor.key` (sin contraseña):

```powershell
infra\certificado.ps1 -Carpeta C:\certificados
```

Repítelo al renovarlo. Los navegadores recuerdan durante un año que el sitio solo se abre con HTTPS, así que renuévalo antes de que venza.

### Secretos

- `.env` tiene las contraseñas de las bases y de RabbitMQ. Limita su lectura a quien administra el servidor y guarda una copia fuera de él, aparte del respaldo.
- La clave que firma las sesiones se genera sola y queda en un volumen de Docker. Si se pierde, se crea otra y las personas vuelven a ingresar.
- El repositorio no contiene ninguna contraseña. No agregues `.env`.

## Operar

| Tarea | Comando | Cada cuánto |
|---|---|---|
| Ver el estado | `docker compose ps` | Cuando haga falta |
| Ver los errores | `docker compose logs --since 24h \| Select-String ERROR` | Cuando llegue una alerta |
| Respaldar | `infra\respaldar.ps1 -Destino \\otro-equipo\respaldos` | Cada día, programado |
| Ensayar la restauración | `infra\restaurar.ps1`, **en otro equipo** | Cada período |
| Detener y reanudar | `docker compose stop` y `docker compose start` | — |

El [README](../README.md#respaldo) explica cómo programar el respaldo, restaurarlo y mantener la réplica de la base del concurso.

**No uses `docker compose down -v`:** elimina las bases y los documentos.

### Actualizar

Hazlo fuera del período de inscripción y con un respaldo reciente.

```powershell
infra\respaldar.ps1 -Destino \\otro-equipo\respaldos
git pull
infra\preparar.ps1
docker compose up -d --build --wait
```

Las bases se actualizan solas al iniciar. Si algo sale mal, lo más seguro es volver a la versión anterior y restaurar el respaldo:

```powershell
git checkout <versión anterior>
docker compose build
infra\restaurar.ps1 -Copia \\otro-equipo\respaldos\<copia>
infra\republicar.ps1
```

Cada cambio de las bases tiene además un guion que lo deshace, en `backend\<servicio>\src\main\resources\db\reversion`. Revertir la primera migración borra la base.

Spring Boot 4.1 recibe correcciones abiertas hasta el 31/07/2027 y Angular 21, hasta junio de 2027. Conviene planificar la actualización antes.

## Si algo falla

Cada servicio se reinicia solo. Los administradores reciben un aviso si deja de responder durante unos tres minutos. La excepción es Concurso, que es quien vigila a los demás: si se detiene, no llega ninguna alerta.

| Lo que se ve | Qué sigue funcionando | Qué hacer |
|---|---|---|
| «El servicio Avisos no responde» | Todo. Los avisos esperan y llegan después | `docker compose logs avisos`; `docker compose restart avisos` |
| «El servicio Acceso no responde» | Las sesiones abiertas, hasta 15 minutos | Igual, con `acceso`. Es lo más urgente: nadie más puede ingresar |
| Las convocatorias y la selección no abren | Ingreso y ayudantías | Igual, con `concurso` |
| «El servicio Ayudantías no responde» | Ingreso, convocatorias y postulaciones | Igual, con `ayudantias` |
| La base del concurso no se recupera | Las consultas, si hay réplica | `infra\replica.ps1 -Promover`. Sin réplica, restaurar el respaldo |
| «Hay avisos sin entregar», «Hay cambios sin aplicar» o «Hay actas sin generar» | Todo lo demás | [Alertas](../README.md#alertas), en el README |
| Una persona informa un error | — | Pídele la hora y busca su solicitud con el identificador `X-Traza` en `docker compose logs` |
| Muchas personas ven «Hay demasiadas solicitudes seguidas» | — | Salen a la red con una misma dirección. Sube `SGAC_LIMITE_DIRECCION` y `SGAC_LIMITE_INGRESOS` |

## Datos personales y conservación (RNF-028)

El sistema guarda cédulas, calificaciones y documentos de estudiantes. **No borra nada por sí solo:** la Facultad debe definir cuánto tiempo se conservan los expedientes, y ese plazo no está confirmado.

Mientras tanto:

1. Los respaldos se eliminan a los 14 días. Se cambia con `-Conservar`.
2. Los registros de los servicios rotan solos y no contienen nombres, cédulas ni correos.
3. Al cerrar un período, guarda un respaldo completo con `-Conservar 3650` en una carpeta aparte de acceso restringido, como archivo de ese período.
4. Una cuenta que ya no se usa se desactiva; no se elimina, porque su historial y la auditoría dependen de ella.
5. Cuando exista un plazo aprobado, el borrado de expedientes vencidos será un cambio del sistema. No debe hacerse a mano sobre las bases.
