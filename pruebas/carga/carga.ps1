# Prueba de carga de las postulaciones (RNF-012, RNF-013 y RNF-020) y caída de una instancia de Concurso durante la carga.
# Crea un ambiente aparte (proyecto sgac-carga) con 350 cuentas ficticias y lo elimina al terminar: no toca el sistema en marcha.
# Conviene detener antes el sistema para que no compita por el procesador. Tarda cerca de cinco minutos.
# Uso: pruebas\carga\carga.ps1
#      pruebas\carga\carga.ps1 -Conservar    no elimina el ambiente, para investigar un resultado
#      pruebas\carga\carga.ps1 -Preparar     solo prepara el ambiente, para medir RNF-020 desde otro equipo con capacidad.ps1
#      pruebas\carga\carga.ps1 -Eliminar     elimina el ambiente que se conservó
param([switch]$Conservar, [switch]$Preparar, [switch]$Eliminar)
$env:COMPOSE_PROJECT_NAME = 'sgac-carga'
$env:COMPOSE_FILE = 'compose.yml;pruebas/carga/compose.carga.yml'
$env:PUERTO_HTTPS = '8643'
$env:PUERTO_HTTP = '8288'
$env:SGAC_PERFILES = 'demo'
. "$PSScriptRoot\..\distribuidas\comun.ps1"
$base = 'https://localhost:8643'
$env:CLAVE = $conf['SGAC_DEMO_CLAVE']
$salida = New-Item -ItemType Directory -Force "$raiz\tmp\carga"
$cultura = [Globalization.CultureInfo]::GetCultureInfo('es-EC')
function Format-Numero($n, [int]$Decimales = 0) { ([double]$n).ToString("N$Decimales", $cultura) }

function Start-K6([string]$Modo, [int]$Convocatoria, [int]$Segundos) {
  Remove-Item "$salida\resultado.json" -ErrorAction SilentlyContinue
  $env:MODO = $Modo; $env:CONVOCATORIA = $Convocatoria; $env:SEGUNDOS = $Segundos
  Start-Process docker -ArgumentList 'compose run --rm -T k6 run --quiet /guiones/postulaciones.js' -NoNewWindow -PassThru -RedirectStandardOutput "$salida\k6.txt" -RedirectStandardError "$salida\k6-avisos.txt"
}
function Wait-K6($Proceso) {
  if (-not $Proceso.WaitForExit(240000)) { throw 'La carga no terminó a tiempo' }
  if (-not (Test-Path "$salida\resultado.json")) { throw "k6 no entregó resultados: $(Get-Content "$salida\k6-avisos.txt" -Tail 5)" }
  Get-Content "$salida\resultado.json" -Raw | ConvertFrom-Json
}
# Cada postulación debe estar una sola vez, con sus tres documentos guardados completos
function Test-Registro([int]$Convocatoria, [int]$Esperadas) {
  $filas = Get-Dato concurso "SELECT count(DISTINCT p.id_postulacion) || ' ' || count(DISTINCT id_estudiante) || ' ' || count(d.id_documento) FROM seleccion.postulacion p JOIN seleccion.oferta USING (id_oferta) LEFT JOIN seleccion.documento_postulacion d USING (id_postulacion) WHERE id_convocatoria = $Convocatoria"
  Assert-Que "Hay $Esperadas postulaciones, una por persona, con todos sus documentos" ($filas -eq "$Esperadas $Esperadas $(3 * $Esperadas)") $filas
}
function Get-Huerfanos {
  $enBase = @((Get-Dato concurso "SELECT clave || ' ' || tamano_bytes FROM soporte.archivo WHERE clave LIKE 'postulaciones/%' ORDER BY 1") -split "`n")
  $enDisco = @(docker compose exec -T -w /archivos concurso find postulaciones -type f -exec stat -c '%n %s' '{}' ';')
  @(Compare-Object $enBase $enDisco)
}

if ($Preparar) { $Conservar = $true }
try {
  if ($Eliminar) { return }
  Write-Host 'Preparación del ambiente'
  Invoke-Compose up -d --wait
  $script:token = Get-Token 'marco.cedeno@uteq.edu.ec'
  # Las cuentas copian la contraseña cifrada de una cuenta ficticia: registrarlas una por una tardaría mucho
  $null = Get-Dato acceso @"
WITH n AS (INSERT INTO seguridad.usuario (cedula, nombres, apellidos, correo, clave_hash, estado)
  SELECT 'CARGA' || i, 'Persona ' || i, 'De Prueba', 'carga' || i || '@uteq.edu.ec', m.clave_hash, 'ACTIVO'
    FROM generate_series(1, 350) i, seguridad.usuario m WHERE m.correo = 'maria.rios@uteq.edu.ec' RETURNING id_usuario),
r AS (INSERT INTO seguridad.usuario_rol (id_usuario, id_rol) SELECT id_usuario, id_rol FROM n, seguridad.rol WHERE codigo = 'ESTUDIANTE')
INSERT INTO academico.estudiante (id_estudiante) SELECT id_usuario FROM n
"@
  $null = Invoke-Api POST '/api/v1/mantenimiento/republicacion'
  Assert-Que 'Concurso recibe las 350 cuentas' (Wait-Hasta { [int](Get-Dato concurso 'SELECT count(*) FROM academico.estudiante') -ge 350 } 90)
  $script:token = Get-Token 'jorge.salazar@uteq.edu.ec'
  $primera = (New-Convocatoria).id
  if ($Preparar) {
    $instancias = @(docker compose ps -q concurso)
    $null = docker update --cpus 1 @instancias
    Write-Host "Ambiente listo, con $($instancias.Count) instancias de un procesador."
    Write-Host "En el otro equipo: pruebas\carga\capacidad.ps1 -Url https://SERVIDOR:8643 -Convocatoria $primera"
    Write-Host "Para dejar una sola instancia: docker stop $($instancias[0].Substring(0, 12))"
    return
  }
  $segunda = (New-Convocatoria 2 2).id
  $instancias = @(docker compose ps -q concurso)

  Write-Host '350 postulaciones de 100 personas a la vez, con otras 50 consultando. Los servicios acaban de iniciar'
  $r = Wait-K6 (Start-K6 inscripcion $primera 30)
  Assert-Que "Menos de 1 % de errores (envíos: $(Format-Numero (100 * $r.enviosConError) 2) %, consultas: $(Format-Numero (100 * $r.consultasConError) 2) %)" ($r.enviosConError -lt 0.01 -and $r.consultasConError -lt 0.01 -and $r.sinRegistrar -eq 0)
  Write-Host "         Envío con 0,9 MB de archivos: mediana $(Format-Numero $r.envio.med) ms; 95 %, $(Format-Numero $r.envio.'p(95)') ms; máximo, $(Format-Numero $r.envio.max) ms"
  Write-Host "         Consulta mientras tanto: mediana $(Format-Numero $r.consulta.med) ms; 95 %, $(Format-Numero $r.consulta.'p(95)') ms"
  Test-Registro $primera 350

  Write-Host '50 personas consultan el estado de su postulación'
  $r = Wait-K6 (Start-K6 consulta $primera 20)
  Assert-Que "El 95 % tarda menos de 300 ms ($(Format-Numero $r.consulta.'p(95)') ms en $($r.consulta.count) consultas)" ($r.consulta.'p(95)' -lt 300 -and $r.consultasConError -eq 0)

  Write-Host 'Solicitudes por segundo con dos instancias y con una, de un procesador cada una'
  # Primero, sin límite: así Java termina de compilar su código antes de medir
  $null = Wait-K6 (Start-K6 capacidad $primera 20)
  $null = docker update --cpus 1 @instancias
  $con2 = (Wait-K6 (Start-K6 capacidad $primera 20)).consulta
  $null = docker stop $instancias[0]
  $con1 = (Wait-K6 (Start-K6 capacidad $primera 20)).consulta
  $veces = $con2.count / $con1.count
  Write-Host "         Dos: $(Format-Numero ($con2.count / 20)) por segundo (95 %, $(Format-Numero $con2.'p(95)') ms). Una: $(Format-Numero ($con1.count / 20)) (95 %, $(Format-Numero $con1.'p(95)') ms)"
  # En un solo equipo las instancias comparten procesador con el gateway y la base (B1 §8): se informa el resultado, sea cual sea
  Write-Host "  $(if ($veces -ge 1.6) { 'BIEN  ' } else { 'AVISO ' }) Dos instancias atienden $(Format-Numero $veces 2) veces lo que una; la meta es 1,6"
  $null = docker update --cpus (docker info -f '{{.NCPU}}') @instancias
  $null = docker start $instancias[0]
  $null = Wait-Hasta { (docker inspect -f '{{.State.Health.Status}}' $instancias[0]) -eq 'healthy' } 60

  Write-Host 'Las 350 postulaciones otra vez, y una instancia termina a la fuerza a mitad de la carga'
  $k6 = Start-K6 inscripcion $segunda 30
  $null = Wait-Hasta { [int](Get-Dato concurso "SELECT count(*) FROM seleccion.postulacion JOIN seleccion.oferta USING (id_oferta) WHERE id_convocatoria = $segunda") -ge 100 } 90
  # Termina la que lleva más tiempo en marcha: la que queda acaba de iniciar
  $null = docker kill $instancias[1]
  $r = Wait-K6 $k6
  Assert-Que "Todas las personas terminan registradas ($($r.registradas))" ($r.registradas -eq 350 -and $r.sinRegistrar -eq 0) $r.sinRegistrar
  Write-Host "         Errores que vieron antes de reintentar: $(Format-Numero (100 * $r.enviosConError) 2) % de los envíos y $(Format-Numero (100 * $r.consultasConError) 2) % de las consultas"
  Test-Registro $segunda 350
  $huerfanos = Get-Huerfanos
  Write-Host "         Archivos sin registro que dejó la instancia terminada: $(@($huerfanos | Where-Object SideIndicator -eq '=>').Count)"
  $faltan = @($huerfanos | Where-Object SideIndicator -eq '<=').Count
  Assert-Que 'Ningún documento registrado falta en el disco ni está incompleto' ($faltan -eq 0) $faltan
  Test-Descartes
} finally {
  # Solo elimina el ambiente de la prueba
  if (-not $Conservar -and $env:COMPOSE_PROJECT_NAME -eq 'sgac-carga') { Invoke-Compose --profile carga down -v }
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
  'COMPOSE_PROJECT_NAME', 'COMPOSE_FILE', 'PUERTO_HTTPS', 'PUERTO_HTTP', 'SGAC_PERFILES', 'CLAVE', 'MODO', 'CONVOCATORIA', 'SEGUNDOS' | ForEach-Object { Remove-Item "env:$_" -ErrorAction SilentlyContinue }
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
