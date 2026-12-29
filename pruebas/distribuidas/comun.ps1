# Funciones que comparten las pruebas distribuidas. Se carga desde ellas; no hace nada por sí sola.
$ErrorActionPreference = 'Stop'
$raiz = Split-Path (Split-Path $PSScriptRoot)
Set-Location $raiz
$conf = @{}
Get-Content .env -Encoding UTF8 | Where-Object { $_ -match '^([A-Z_]+)=(.*)$' } | ForEach-Object { $conf[$Matches[1]] = $Matches[2] }
$base = "https://localhost:$($conf['PUERTO_HTTPS'])"
$temporal = New-Item -ItemType Directory -Force "$raiz\tmp\distribuidas"
$script:token = ''
$script:fallas = 0

# Envía una solicitud y devuelve estado, cuerpo y segundos
function Invoke-Api([string]$Metodo, [string]$Ruta, $Cuerpo, [string[]]$Extra = @()) {
  $parametros = @('-k', '-s', '-X', $Metodo, "$base$Ruta", '-o', "$temporal\respuesta.json", '-w', '%{http_code} %{time_total}', '-m', '20', '-D', "$temporal\cabeceras.txt") + $Extra
  if ($script:token) { $parametros += @('-H', "Authorization: Bearer $($script:token)") }
  if ($null -ne $Cuerpo) {
    [IO.File]::WriteAllText("$temporal\solicitud.json", ($Cuerpo | ConvertTo-Json -Depth 6), (New-Object Text.UTF8Encoding($false)))
    $parametros += @('-H', 'Content-Type: application/json', '--data-binary', "@$temporal\solicitud.json")
  }
  Remove-Item "$temporal\respuesta.json" -ErrorAction SilentlyContinue
  $r = (& curl.exe @parametros) -split ' '
  $script:traza = (Get-Content "$temporal\cabeceras.txt" -ErrorAction SilentlyContinue | Where-Object { $_ -match '^x-traza: ([0-9a-f]{32})$' } | ForEach-Object { $Matches[1] }) -join ''
  $texto = if (Test-Path "$temporal\respuesta.json") { [IO.File]::ReadAllText("$temporal\respuesta.json") } else { '' }
  [pscustomobject]@{ Estado = [int]$r[0]; Segundos = [double]::Parse($r[1], [Globalization.CultureInfo]::InvariantCulture); Cuerpo = $(try { $texto | ConvertFrom-Json } catch { $texto }) }
}
function Assert-Que([string]$Que, [bool]$Cumple, $Detalle = '') {
  if ($Cumple) { Write-Host "  BIEN   $Que" } else { Write-Host "  FALLA  $Que  $Detalle" -ForegroundColor Red; $script:fallas++ }
}
function Wait-Hasta([scriptblock]$Condicion, [int]$Segundos = 45) {
  $fin = (Get-Date).AddSeconds($Segundos)
  while ((Get-Date) -lt $fin) { if (& $Condicion) { return $true }; Start-Sleep -Milliseconds 500 }
  return $false
}
function Get-Dato([string]$Base, [string]$Sql) { (docker compose exec -T "bd-$Base" psql -U propietario -d $Base -tAc $Sql) -join "`n" }
function Invoke-Compose { $anterior = $ErrorActionPreference; $ErrorActionPreference = 'Continue'; docker compose @args 2>&1 | Out-Null; $ErrorActionPreference = $anterior }

# Inicia sesión con una cuenta ficticia y devuelve su token
function Get-Token([string]$Correo) {
  $script:token = ''
  $s = Invoke-Api POST '/api/v1/sesion' @{ correo = $Correo; clave = $conf['SGAC_DEMO_CLAVE'] }
  if ($s.Estado -ne 200) { throw "No se pudo iniciar sesión como $($Correo): $($s.Estado). ¿El sistema está en marcha con datos ficticios?" }
  $s.Cuerpo.token
}

function Test-Descartes {
  $colas = @(docker compose exec -T rabbitmq rabbitmqctl list_queues -q name messages | Where-Object { $_ -match 'descartes' })
  Assert-Que 'Las colas de descartes están vacías' ($colas.Count -gt 0 -and -not ($colas | Where-Object { $_ -notmatch '\s0$' })) ($colas -join '; ')
}
