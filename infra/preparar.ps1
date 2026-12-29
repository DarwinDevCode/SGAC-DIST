# Crea el archivo .env a partir de .env.example, con contraseñas aleatorias. No reemplaza uno existente.
# Uso: infra\preparar.ps1          solo la estructura
#      infra\preparar.ps1 -Demo    además, datos ficticios
param([switch]$Demo)
$ErrorActionPreference = 'Stop'
$raiz = Split-Path $PSScriptRoot
$destino = Join-Path $raiz '.env'
if (Test-Path $destino) { Write-Host 'El archivo .env ya existe. No se modificó.'; return }

$azar = [System.Security.Cryptography.RandomNumberGenerator]::Create()
function New-Clave([int]$Longitud = 24) {
  $letras = 'abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789'
  $bytes = New-Object byte[] $Longitud
  $azar.GetBytes($bytes)
  -join ($bytes | ForEach-Object { $letras[$_ % $letras.Length] })
}

$lineas = Get-Content (Join-Path $raiz '.env.example') -Encoding UTF8 | ForEach-Object {
  if ($_ -match '^([A-Z_]*CLAVE)=$') { "$($Matches[1])=$(New-Clave)" }
  elseif ($_ -eq 'SGAC_PERFILES=' -and $Demo) { 'SGAC_PERFILES=demo' }
  else { $_ }
}
[System.IO.File]::WriteAllLines($destino, $lineas, (New-Object System.Text.UTF8Encoding($false)))
Write-Host 'Se creó .env con contraseñas aleatorias.'
Write-Host 'El correo y la contraseña del primer administrador están en SGAC_ADMIN_CORREO y SGAC_ADMIN_CLAVE.'
if ($Demo) { Write-Host 'La contraseña de las cuentas ficticias está en SGAC_DEMO_CLAVE.' }