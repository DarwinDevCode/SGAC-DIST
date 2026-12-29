# Réplica de la base del concurso: recibe cada cambio al instante, atiende las consultas si la principal falla y puede ocupar su lugar.
# En el mismo equipo protege de una falla de la base, no de la del equipo. No reemplaza al respaldo: un borrado también se replica.
# Uso: infra\replica.ps1 -Crear        la crea, o la hace de nuevo si quedó atrasada
#      infra\replica.ps1 -Estado       dice si está al día
#      infra\replica.ps1 -Promover     cuando la principal no se puede recuperar: la reemplaza por la réplica
#      infra\replica.ps1 -Promover -SinPreguntar
param([switch]$Crear, [switch]$Estado, [switch]$Promover, [switch]$SinPreguntar)
$ErrorActionPreference = 'Stop'
$raiz = Split-Path $PSScriptRoot
Set-Location $raiz
$inicio = Get-Date
$env:COMPOSE_PROFILES = (@("$env:COMPOSE_PROFILES".Split(',') | Where-Object { $_ -and $_ -ne 'replica' }) + 'replica') -join ','

function Invoke-Paso([string]$Que, [string[]]$Parametros) {
  $ErrorActionPreference = 'Continue'
  $salida = docker compose @Parametros 2>&1
  if ($LASTEXITCODE) { throw "$Que falló: $($salida -join ' ')" }
}
function Get-Dato([string]$Servicio, [string]$Sql) {
  $ErrorActionPreference = 'Continue'
  $r = docker compose exec -T $Servicio psql -h 127.0.0.1 -U propietario -d concurso -v ON_ERROR_STOP=1 -tAc $Sql 2>$null
  if ($LASTEXITCODE) { return $null }
  "$r".Trim()
}
function Get-Clave { (Get-Content .env -Encoding UTF8 | Where-Object { $_ -match '^BD_CONCURSO_REPLICA_CLAVE=' }).Split('=', 2)[1] }

function New-Replica {
  $clave = Get-Clave
  if ($clave -notmatch '^[A-Za-z0-9]{16,}$') { throw 'Falta BD_CONCURSO_REPLICA_CLAVE en .env. Ejecuta infra\preparar.ps1.' }
  Invoke-Paso 'Iniciar la base principal' @('up', '-d', '--wait', 'bd-concurso')
  # La clave va por la entrada estándar: así no queda a la vista en la lista de procesos
  $sql = "DO `$`$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'replicador') THEN CREATE ROLE replicador LOGIN REPLICATION; END IF; END `$`$; ALTER ROLE replicador PASSWORD '$clave';"
  $null = $sql | docker compose exec -T bd-concurso psql -q -U propietario -d concurso -v ON_ERROR_STOP=1
  if ($LASTEXITCODE) { throw 'No se pudo crear la cuenta de la réplica.' }
  Invoke-Paso 'Detener la réplica' @('rm', '-sf', 'bd-concurso-replica')
  Invoke-Paso 'Vaciar la réplica' @('run', '--rm', '-T', '--no-deps', 'bd-concurso-traspaso', 'vaciar')
  Invoke-Paso 'Copiar la base principal' @('up', '-d', '--wait', 'bd-concurso-replica')
}
# Desde ahora «docker compose up» también inicia la réplica
function Save-Perfil {
  $texto = [IO.File]::ReadAllText("$raiz\.env")
  $m = [regex]::Match($texto, '(?m)^COMPOSE_PROFILES=([^\r\n]*)')
  $perfiles = (@($m.Groups[1].Value.Split(',') | Where-Object { $_ -and $_ -ne 'replica' }) + 'replica') -join ','
  $texto = if ($m.Success) { $texto.Remove($m.Index, $m.Length).Insert($m.Index, "COMPOSE_PROFILES=$perfiles") } else { $texto.TrimEnd() + "`r`nCOMPOSE_PROFILES=$perfiles`r`n" }
  [IO.File]::WriteAllText("$raiz\.env", $texto, (New-Object Text.UTF8Encoding($false)))
}

if ($Crear) {
  New-Replica
  Save-Perfil
  # Concurso empieza a vigilarla
  Invoke-Paso 'Reiniciar Concurso' @('up', '-d', '--wait', 'concurso')
  Write-Host "Réplica lista en $([int]((Get-Date) - $inicio).TotalSeconds) s."
} elseif ($Promover) {
  $situacion = Get-Dato 'bd-concurso-replica' 'SELECT pg_is_in_recovery()'
  if (-not $situacion) { throw 'La réplica no responde: no se puede promover. Inicia su contenedor o restaura el último respaldo.' }
  $principal = Get-Dato 'bd-concurso' 'SELECT 1'
  if (-not $SinPreguntar) {
    if ($principal) { Write-Host 'La base principal responde. Promueve la réplica solo si sus datos están dañados.' }
    Write-Host "El último cambio que recibió la réplica es de $(Get-Dato 'bd-concurso-replica' "SELECT coalesce(to_char(pg_last_xact_replay_timestamp(), 'DD/MM/YYYY HH24:MI:SS'), 'la copia inicial')"). Los posteriores, si los hay, se pierden."
    if ((Read-Host 'Escribe PROMOVER para continuar') -cne 'PROMOVER') { Write-Host 'No se cambió nada.'; return }
  }
  Invoke-Paso 'Detener la base principal' @('stop', 'bd-concurso')
  Invoke-Paso 'Apartar los datos anteriores' @('run', '--rm', '-T', '--no-deps', 'bd-concurso-traspaso', 'apartar')
  if ($situacion -eq 't' -and (Get-Dato 'bd-concurso-replica' 'SELECT pg_promote(true, 60)') -ne 't') { throw 'La réplica no terminó de promoverse. Vuelve a ejecutar este guion.' }
  Write-Host "El concurso vuelve a guardar cambios ($([int]((Get-Date) - $inicio).TotalSeconds) s)."
  Invoke-Paso 'Detener la réplica' @('stop', 'bd-concurso-replica')
  Invoke-Paso 'Traspasar los datos' @('run', '--rm', '-T', '--no-deps', 'bd-concurso-traspaso', 'traspasar')
  New-Replica
  Invoke-Paso 'Iniciar el sistema' @('up', '-d', '--wait')
  Write-Host "Los datos de la réplica ocupan el lugar de la base principal y hay una réplica nueva ($([int]((Get-Date) - $inicio).TotalSeconds) s)."
  Write-Host 'Los datos anteriores quedan en el volumen datos-concurso, en una carpeta «anterior» con la fecha.'
} else {
  $r = Get-Dato 'bd-concurso' "SELECT state || ' ' || pg_wal_lsn_diff(pg_current_wal_lsn(), replay_lsn)::bigint FROM pg_stat_replication WHERE usename = 'replicador' AND application_name = 'walreceiver'"
  if ($null -eq $r) { Write-Host 'La base principal no responde.' }
  elseif ($r -match '^streaming (\d+)$') { Write-Host "La réplica está al día: le faltan $($Matches[1]) bytes por aplicar." }
  else { Write-Host 'La réplica no está recibiendo cambios. Revisa su contenedor; si quedó atrasada, ejecuta infra\replica.ps1 -Crear.' }
}
