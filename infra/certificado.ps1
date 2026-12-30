# Instala el certificado HTTPS del servidor y lo activa sin detener el sistema.
# Uso: infra\certificado.ps1 -Carpeta <carpeta con servidor.crt y servidor.key>
param([Parameter(Mandatory)][string]$Carpeta)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)
$origen = (Resolve-Path $Carpeta).Path
foreach ($archivo in 'servidor.crt', 'servidor.key') { if (-not (Test-Path "$origen\$archivo" -PathType Leaf)) { throw "Falta $archivo en $origen." } }

$ErrorActionPreference = 'Continue'
# Comprueba que son pareja y están vigentes antes de reemplazar los actuales
$salida = @(docker compose run --rm --no-deps -v "$($origen):/origen:ro" -v "$PWD\infra\llaves\instalar.sh:/instalar.sh:ro" llaves sh /instalar.sh 2>&1 | ForEach-Object { "$_" } | Where-Object { $_ -match '\S' -and $_ -notmatch 'RemoteException' })
if ($LASTEXITCODE) { Write-Host "No se instaló. $($salida[-1])" -ForegroundColor Red; exit 1 }
# Nginx vuelve a leer el certificado sin cortar las conexiones
$salida = docker compose kill -s HUP web 2>&1
if ($LASTEXITCODE) { Write-Host 'Se instaló. Para activarlo, inicia el sistema con docker compose up -d.' -ForegroundColor Yellow; exit 0 }
Write-Host 'Certificado instalado.'
