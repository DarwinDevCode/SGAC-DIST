# Reemplaza las bases y los archivos del SGAC por los de una copia de respaldar.ps1. Lo que se registró después de la copia se pierde.
# Sirve también en un equipo nuevo, después de infra\preparar.ps1 y docker compose build.
# Uso: infra\restaurar.ps1 -Copia <carpeta de la copia>
#      infra\restaurar.ps1 -Copia <carpeta> -SinPreguntar     no pide confirmación
param([Parameter(Mandatory)][string]$Copia, [switch]$SinPreguntar)
$ErrorActionPreference = 'Stop'
$Copia = (Resolve-Path $Copia).ProviderPath
Set-Location (Split-Path $PSScriptRoot)
$inicio = Get-Date
$bases = 'acceso', 'concurso', 'ayudantias', 'avisos'
$conArchivos = 'concurso', 'ayudantias'

function Invoke-Paso([string]$Que, [string[]]$Parametros) {
  $ErrorActionPreference = 'Continue'
  $salida = docker compose @Parametros 2>&1
  if ($LASTEXITCODE) { throw "$Que falló: $($salida -join ' ')" }
}

# Antes de tocar nada se comprueba que la copia esté completa
$huellas = @{}
Get-Content "$Copia\huellas.txt" | ForEach-Object { $h, $n = $_ -split '  ', 2; $huellas[$n] = $h }
foreach ($archivo in @($bases | ForEach-Object { "$_.dump" }) + @($conArchivos | ForEach-Object { "archivos-$_.tar" })) {
  if (-not $huellas[$archivo] -or (Get-FileHash "$Copia\$archivo").Hash -ne $huellas[$archivo]) { throw "La copia está incompleta o dañada: $archivo" }
}
if (-not $SinPreguntar) {
  Write-Host "Se reemplazarán todos los datos actuales del SGAC por los de $(Split-Path $Copia -Leaf)."
  if ((Read-Host 'Escribe RESTAURAR para continuar') -cne 'RESTAURAR') { Write-Host 'No se cambió nada.'; return }
}

Invoke-Paso 'Detener los servicios' (@('stop', 'web', 'gateway') + $bases)
Invoke-Paso 'Iniciar las bases' (@('up', '-d', '--wait', 'rabbitmq') + @($bases | ForEach-Object { "bd-$_" }))
foreach ($base in $bases) {
  Invoke-Paso "Restaurar $base" @('cp', "$Copia\$base.dump", "bd-$($base):/tmp/copia.dump")
  Invoke-Paso "Restaurar $base" @('exec', '-T', "bd-$base", 'pg_restore', '-U', 'propietario', '-d', 'postgres', '--clean', '--if-exists', '--create', '--exit-on-error', '/tmp/copia.dump')
  Invoke-Paso 'La limpieza' @('exec', '-T', '-u', 'root', "bd-$base", 'rm', '-f', '/tmp/copia.dump')
}
foreach ($servicio in $conArchivos) {
  Invoke-Paso "Restaurar los archivos de $servicio" @('run', '--rm', '-T', '--no-deps', '-v', "$($Copia):/copia:ro", '--entrypoint', 'sh', $servicio, '-c', "find /archivos -mindepth 1 -delete && tar -C /archivos -xf /copia/archivos-$servicio.tar")
}
# Los eventos que esperaban en las colas son posteriores a la copia
docker compose exec -T rabbitmq rabbitmqctl list_queues -q name | Where-Object { $_ -match '^[a-z.-]+$' -and $_ -ne 'name' } | ForEach-Object {
  Invoke-Paso 'Vaciar las colas' @('exec', '-T', 'rabbitmq', 'rabbitmqctl', 'purge_queue', $_)
}
Invoke-Paso 'Iniciar el sistema' @('up', '-d', '--wait')
Write-Host "Datos restaurados en $([int]((Get-Date) - $inicio).TotalSeconds) s. Ejecuta ahora infra\republicar.ps1 para que todos los servicios tengan los mismos datos."
