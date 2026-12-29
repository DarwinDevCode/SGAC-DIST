# Comprueba la réplica de la base del concurso: se crea, atiende las consultas con la principal detenida, la reemplaza y no se pierde nada.
# Crea un ambiente aparte (proyecto sgac-replica) y lo elimina al terminar: no toca el sistema en marcha. Tarda cerca de tres minutos.
$env:COMPOSE_PROJECT_NAME = 'sgac-replica'
$env:PUERTO_HTTPS = '8843'
$env:PUERTO_HTTP = '8488'
$env:SGAC_PERFILES = 'demo'
$env:SGAC_VIGILANCIA = '2s'
$env:COMPOSE_PROFILES = 'replica'
. "$PSScriptRoot\comun.ps1"
$base = 'https://localhost:8843'
$entorno = [IO.File]::ReadAllBytes("$raiz\.env")
$filas = "SELECT (SELECT count(*) FROM seleccion.convocatoria) || ' ' || (SELECT count(*) FROM seleccion.postulacion) || ' ' || (SELECT count(*) FROM soporte.auditoria) || ' ' || (SELECT count(*) FROM soporte.evento)"
function Get-DeReplica([string]$Sql) { (docker compose exec -T bd-concurso-replica psql -h 127.0.0.1 -U propietario -d concurso -tAc $Sql) -join "`n" }
function Get-Alertas([string]$Problema) { [int](Get-Dato concurso "SELECT count(*) FROM soporte.evento WHERE tipo = 'alerta.operacion' AND datos->'datos'->>'problema' = '$Problema'") }

try {
  Write-Host 'Preparación del ambiente'
  Invoke-Compose up -d --wait llaves rabbitmq bd-acceso bd-concurso bd-avisos bd-ayudantias
  & "$raiz\infra\replica.ps1" -Crear
  Invoke-Compose up -d --wait
  $coordinador = Get-Token 'jorge.salazar@uteq.edu.ec'
  $maria = Get-Token 'maria.rios@uteq.edu.ec'
  $marco = Get-Token 'marco.cedeno@uteq.edu.ec'
  $script:token = $coordinador
  $primera = New-Convocatoria
  Assert-Que 'La réplica recibe la convocatoria' (Wait-Hasta { (Get-DeReplica $filas) -eq (Get-Dato concurso $filas) } 10)
  $estado = & "$raiz\infra\replica.ps1" -Estado 6>&1
  Assert-Que 'Informa que está al día' ("$estado" -match 'está al día') $estado

  Write-Host 'La base principal se detiene'
  $antes = Get-Dato concurso $filas
  Invoke-Compose kill bd-concurso
  $reloj = [Diagnostics.Stopwatch]::StartNew()
  $script:token = $maria
  Assert-Que 'Se puede seguir consultando' (Wait-Hasta { (Invoke-Api GET "/api/v1/convocatorias/$($primera.id)").Estado -eq 200 } 30)
  Write-Host "         Las consultas volvieron en $([Math]::Round($reloj.Elapsed.TotalSeconds, 1)) s"
  $buenas = @(1..20 | ForEach-Object { Invoke-Api GET '/api/v1/convocatorias' } | Where-Object { $_.Estado -eq 200 })
  Assert-Que "Veinte consultas seguidas responden (la más lenta, $(($buenas | Measure-Object Segundos -Maximum).Maximum) s)" ($buenas.Count -eq 20) $buenas.Count
  $script:token = $coordinador
  $r = Invoke-Api POST "/api/v1/convocatorias/$($primera.id)/anulacion" @{ motivo = 'No debe registrarse' }
  Assert-Que 'Un cambio se rechaza y se explica' ($r.Estado -eq 503 -and $r.Cuerpo.detail -match 'solo puedes consultar') "$($r.Estado) $($r.Cuerpo.detail)"
  # Una cuenta nueva mientras Concurso no puede guardar
  $script:token = $marco
  $sof = (Invoke-Api GET '/api/v1/carreras').Cuerpo | Where-Object { $_.codigo -eq 'SOF' }
  $r = Invoke-Api POST '/api/v1/asignaturas' @{ idCarrera = $sof.id; codigo = 'REPL-1'; nombre = 'Creada sin la base del concurso'; nivel = 1 }
  Assert-Que 'Los demás servicios trabajan con normalidad' ($r.Estado -eq 201) $r.Estado

  Write-Host 'La réplica ocupa su lugar'
  & "$raiz\infra\replica.ps1" -Promover -SinPreguntar
  $filasAntes = $antes -split ' '; $filasAhora = (Get-Dato concurso $filas) -split ' '
  Assert-Que 'No se perdió nada' ($filasAntes[0] -eq $filasAhora[0] -and $filasAntes[1] -eq $filasAhora[1] -and [int]$filasAhora[2] -ge [int]$filasAntes[2] -and [int]$filasAhora[3] -ge [int]$filasAntes[3]) "$antes / $filasAhora"
  Assert-Que 'El cambio que esperaba llega a Concurso' (Wait-Hasta { (Get-Dato concurso "SELECT count(*) FROM academico.asignatura WHERE codigo = 'REPL-1'") -eq '1' })
  $script:token = $coordinador
  $segunda = New-Convocatoria 1 2
  Assert-Que 'Se puede publicar otra convocatoria' ($segunda.id -gt $primera.id) $segunda.id
  Assert-Que 'La réplica nueva la recibe' (Wait-Hasta { (Get-DeReplica $filas) -eq (Get-Dato concurso $filas) } 10)
  Assert-Que 'La cuenta del servicio sigue sin poder cambiar la auditoría' ((Get-Dato concurso "SELECT has_table_privilege('concurso', 'soporte.auditoria', 'DELETE')") -eq 'f')
  Test-Descartes

  Write-Host 'La réplica se detiene'
  Invoke-Compose stop bd-concurso-replica
  Assert-Que 'El sistema sigue guardando' ((New-Convocatoria 1 3).id -gt $segunda.id)
  Assert-Que 'Los administradores reciben la alerta' (Wait-Hasta { (Get-Alertas 'replica') -eq 1 } 30)
  Invoke-Compose start bd-concurso-replica
  Assert-Que 'Al volver se pone al día sola' (Wait-Hasta { (Get-DeReplica $filas) -eq (Get-Dato concurso $filas) } 30)
} finally {
  # Solo elimina el ambiente de la prueba
  if ($env:COMPOSE_PROJECT_NAME -eq 'sgac-replica') { Invoke-Compose --profile replica --profile traspaso down -v }
  [IO.File]::WriteAllBytes("$raiz\.env", $entorno)
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
  'COMPOSE_PROJECT_NAME', 'PUERTO_HTTPS', 'PUERTO_HTTP', 'SGAC_PERFILES', 'SGAC_VIGILANCIA', 'COMPOSE_PROFILES' | ForEach-Object { Remove-Item "env:$_" -ErrorAction SilentlyContinue }
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
