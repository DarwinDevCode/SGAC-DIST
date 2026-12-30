# Comprueba que cada migración se puede revertir (RNF-026): aplica todas, las revierte una por una y las vuelve a aplicar.
# Después de cada reversión la estructura debe ser la misma que antes de aplicar esa migración.
# Usa una base temporal que se elimina al terminar. Necesita Docker. Uso: pruebas\distribuidas\migraciones.ps1
$ErrorActionPreference = 'Stop'
$raiz = Split-Path (Split-Path $PSScriptRoot)
$base = "sgac-migraciones-$PID"
$fallas = 0
function Invoke-Sql([string]$Servicio, [string]$Archivo) {
  docker exec $base psql -q -v ON_ERROR_STOP=1 -U propietario -d $Servicio -1 -f "/$Servicio/db/$Archivo" | Out-Null
  if ($LASTEXITCODE) { throw "Falló $Servicio/$Archivo" }
}
# Estructura y cantidad de filas de cada tabla, menos la auditoría y los eventos, que conservan lo ocurrido
function Get-Estado([string]$Servicio) {
  $estructura = (docker exec $base pg_dump -U propietario -d $Servicio --schema-only --restrict-key=x) -join "`n"
  $filas = (docker exec $base psql -U propietario -d $Servicio -tAc "SELECT string_agg(format('%s.%s=%s', schemaname, relname, (xpath('/row/n/text()', query_to_xml(format('SELECT count(*) AS n FROM %I.%I', schemaname, relname), false, true, '')))[1]), ' ' ORDER BY 1) FROM (SELECT schemaname, relname FROM pg_stat_user_tables WHERE relname NOT IN ('auditoria', 'evento') ORDER BY 1, 2) t") -join ''
  "$estructura`n$filas"
}
try {
  $volumenes = 'acceso', 'concurso', 'ayudantias', 'avisos' | ForEach-Object { '-v'; "$raiz\backend\$_\src\main\resources\db:/$_/db:ro" }
  docker run -d --rm --name $base -e POSTGRES_USER=propietario -e POSTGRES_PASSWORD=temporal -e PGOPTIONS='-c client_min_messages=warning' @volumenes postgres:18.7-alpine | Out-Null
  $fin = (Get-Date).AddSeconds(40)
  $ErrorActionPreference = 'Continue'
  while ((Get-Date) -lt $fin -and -not ("$(docker logs $base 2>&1)" -match 'init process complete')) { Start-Sleep -Milliseconds 500 }
  do { Start-Sleep -Milliseconds 300; docker exec $base pg_isready -h 127.0.0.1 -U propietario *> $null } while ($LASTEXITCODE -and (Get-Date) -lt $fin)
  $ErrorActionPreference = 'Stop'
  docker exec $base psql -q -U propietario -c 'CREATE ROLE sgac_aplicacion NOLOGIN' | Out-Null
  foreach ($s in 'acceso', 'concurso', 'ayudantias', 'avisos') {
    docker exec $base psql -q -U propietario -c "CREATE DATABASE $s" | Out-Null
    $archivos = @(Get-ChildItem "$raiz\backend\$s\src\main\resources\db\migration\V*.sql" | Sort-Object { [int]($_.Name -replace '^V(\d+)__.*', '$1') } | ForEach-Object Name)
    $antes = @(foreach ($a in $archivos) { Get-Estado $s; Invoke-Sql $s "migration/$a" })
    $final = Get-Estado $s
    for ($i = $archivos.Count - 1; $i -ge 0; $i--) {
      Invoke-Sql $s "reversion/$($archivos[$i])"
      if ((Get-Estado $s) -ne $antes[$i]) { Write-Host "  FALLA  $s/$($archivos[$i]) no deja la base como estaba" -ForegroundColor Red; $fallas++ }
    }
    foreach ($a in $archivos) { Invoke-Sql $s "migration/$a" }
    if ((Get-Estado $s) -eq $final) { Write-Host "  BIEN   $($s): $($archivos.Count) migraciones aplicadas, revertidas y aplicadas de nuevo" } else { Write-Host "  FALLA  $($s): al aplicarlas de nuevo el resultado es distinto" -ForegroundColor Red; $fallas++ }
  }
} finally { docker stop $base 2>$null | Out-Null }
if ($fallas) { exit 1 }
Write-Host 'Todo bien' -ForegroundColor Green
