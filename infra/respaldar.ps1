# Copia las bases y los archivos del SGAC sin detenerlo (RNF-015). Cada copia queda en su propia carpeta, con las huellas para comprobarla.
# Uso: infra\respaldar.ps1 -Destino <carpeta>                 usa una carpeta de otro equipo: si falla el servidor, ahí sigue la copia
#      infra\respaldar.ps1 -Destino <carpeta> -Conservar 30   elimina las copias que tengan más días (por defecto, 14)
# La copia tiene datos personales y contraseñas cifradas: limita quién puede leer esa carpeta. No incluye .env: guárdalo aparte.
param([Parameter(Mandatory)][string]$Destino, [ValidateRange(1, 3650)][int]$Conservar = 14)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)
$inicio = Get-Date
$carpeta = Join-Path (New-Item -ItemType Directory -Force $Destino).FullName "sgac-$($inicio.ToString('yyyyMMdd-HHmmss'))"
$parcial = "$carpeta.incompleta"
$null = New-Item -ItemType Directory $parcial

function Invoke-Paso([string]$Que, [string[]]$Parametros) {
  $ErrorActionPreference = 'Continue'
  $salida = docker compose @Parametros 2>&1
  if ($LASTEXITCODE) { throw "$Que falló: $($salida -join ' ')" }
}

# Quien envía eventos va después de quien los recibe: si la copia de quien recibe fuera posterior, tomaría por antiguos los que se envíen al restaurarse.
# Los archivos van después de las bases: así todo documento registrado está en la copia
foreach ($base in 'avisos', 'ayudantias', 'concurso', 'acceso') {
  Invoke-Paso "La copia de $base" @('exec', '-T', "bd-$base", 'pg_dump', '-U', 'propietario', '-Fc', '-f', '/tmp/copia.dump', $base)
  Invoke-Paso "La copia de $base" @('cp', "bd-$($base):/tmp/copia.dump", "$parcial\$base.dump")
  Invoke-Paso 'La limpieza' @('exec', '-T', "bd-$base", 'rm', '/tmp/copia.dump')
}
foreach ($servicio in 'concurso', 'ayudantias') {
  Invoke-Paso "La copia de los archivos de $servicio" @('exec', '-T', $servicio, 'tar', '-C', '/archivos', '-cf', '/tmp/archivos.tar', '.')
  Invoke-Paso "La copia de los archivos de $servicio" @('cp', '--index', '1', "$($servicio):/tmp/archivos.tar", "$parcial\archivos-$servicio.tar")
  Invoke-Paso 'La limpieza' @('exec', '-T', $servicio, 'rm', '/tmp/archivos.tar')
}

Get-ChildItem $parcial -File | ForEach-Object { "$((Get-FileHash $_.FullName).Hash.ToLower())  $($_.Name)" } | Set-Content "$parcial\huellas.txt" -Encoding ascii
# Toma su nombre definitivo cuando está completa
Rename-Item $parcial (Split-Path $carpeta -Leaf)

# Solo elimina carpetas con el nombre que pone este guion
Get-ChildItem $Destino -Directory | Where-Object { $_.Name -match '^sgac-\d{8}-\d{6}(\.incompleta)?$' -and $_.CreationTime -lt $inicio.AddDays(-$Conservar) } | ForEach-Object {
  Remove-Item $_.FullName -Recurse -Force
  Write-Host "Se eliminó la copia antigua $($_.Name)."
}
$tamano = (Get-ChildItem $carpeta -File | Measure-Object Length -Sum).Sum / 1MB
Write-Host "Copia completa en $carpeta ($([Math]::Round($tamano, 1)) MB, $([int]((Get-Date) - $inicio).TotalSeconds) s)."
