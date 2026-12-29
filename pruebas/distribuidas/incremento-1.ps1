# Comprueba, con el sistema en marcha y datos ficticios, qué pasa cuando falla una parte.
# Detiene y reanuda RabbitMQ y Acceso de este proyecto; no toca otros contenedores. Tarda cerca de un minuto.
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
    [IO.File]::WriteAllText("$temporal\solicitud.json", ($Cuerpo | ConvertTo-Json), (New-Object Text.UTF8Encoding($false)))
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

try {
  Write-Host 'Sesión'
  $s = Invoke-Api POST '/api/v1/sesion' @{ correo = 'marco.cedeno@uteq.edu.ec'; clave = $conf['SGAC_DEMO_CLAVE'] }
  Assert-Que 'El administrador ingresa' ($s.Estado -eq 200) $s.Estado
  $script:token = $s.Cuerpo.token
  Assert-Que 'Las rutas internas no existen desde fuera' ((Invoke-Api GET '/api/interno/personas/1').Estado -eq 404)

  $rosa = (Invoke-Api GET '/api/v1/cuentas?texto=rosa.villamar').Cuerpo.contenido[0]
  function Set-Nombre([string]$Nombres, [string[]]$Extra = @()) {
    Invoke-Api PUT "/api/v1/cuentas/$($rosa.id)" @{ cedula = $rosa.cedula; nombres = $Nombres; apellidos = $rosa.apellidos; correo = $rosa.correo } $Extra
  }
  function Get-NombreEnAvisos { Get-Dato avisos "SELECT nombres FROM seguridad.usuario WHERE id_usuario = $($rosa.id)" }

  Write-Host 'Auditoría'
  $r = Set-Nombre 'Rosa Elena' @('-H', 'X-Forwarded-For: 203.0.113.9')
  Assert-Que 'Se cambia un nombre' ($r.Estado -eq 200) $r.Estado
  $ip = Get-Dato acceso "SELECT host(ip) FROM soporte.auditoria WHERE tabla = 'seguridad.usuario' ORDER BY id_auditoria DESC LIMIT 1"
  Assert-Que 'Queda la dirección real, no la que inventa el navegador' ($ip -and $ip -ne '203.0.113.9') "ip: $ip"

  Write-Host 'Una misma traza en todo el recorrido'
  $r = Set-Nombre 'Rosa Isabel'
  $traza = $script:traza
  Assert-Que 'La respuesta trae su identificador' ($traza.Length -eq 32) $traza
  foreach ($servicio in 'web', 'gateway', 'acceso', 'avisos') {
    Assert-Que "Aparece en los registros de $servicio" ($traza -and (Wait-Hasta { (docker compose logs --since 1m $servicio) -match $traza } 10))
  }

  Write-Host 'RabbitMQ detenido'
  Invoke-Compose stop rabbitmq
  $r = Set-Nombre 'Rosa Luz'
  Assert-Que 'Acceso sigue guardando cambios' ($r.Estado -eq 200) $r.Estado
  Start-Sleep 2
  Assert-Que 'Avisos todavía no lo sabe' ((Get-NombreEnAvisos) -ne 'Rosa Luz')
  Invoke-Compose start rabbitmq
  Assert-Que 'Al reanudarlo, el cambio llega a Avisos' (Wait-Hasta { (Get-NombreEnAvisos) -eq 'Rosa Luz' } 70)

  Write-Host 'Eventos repetidos'
  $personas = Get-Dato acceso 'SELECT count(*) FROM seguridad.usuario'
  1..2 | ForEach-Object { $r = Invoke-Api POST '/api/v1/mantenimiento/republicacion' }
  Assert-Que 'Se vuelve a publicar el estado completo' ($r.Estado -eq 200) $r.Estado
  Assert-Que 'Avisos los recibe todos' (Wait-Hasta { (Get-Dato acceso 'SELECT count(*) FROM soporte.evento WHERE procesado_en IS NULL') -eq '0' })
  Start-Sleep 2
  Assert-Que 'No hay personas repetidas ni faltantes' ((Get-Dato avisos 'SELECT count(*) FROM seguridad.usuario') -eq $personas)
  $descartes = docker compose exec -T rabbitmq rabbitmqctl list_queues -q name messages | Where-Object { $_ -match 'descartes' }
  Assert-Que 'La cola de descartes está vacía' ($descartes -match '\s0$') $descartes

  Write-Host 'Acceso detenido con la sesión abierta'
  Invoke-Compose stop acceso
  $r = Invoke-Api GET '/api/v1/periodos'
  Assert-Que 'Responde 503 con un mensaje claro' ($r.Estado -eq 503 -and $r.Cuerpo.detail -match 'no está disponible') $r.Estado
  Assert-Que "Responde sin hacer esperar ($($r.Segundos) s)" ($r.Segundos -lt 8)
  Invoke-Compose start acceso
  Assert-Que 'Al reanudarlo, la misma sesión sigue sirviendo' (Wait-Hasta { (Invoke-Api GET '/api/v1/periodos').Estado -eq 200 } 60)

  $null = Set-Nombre $rosa.nombres
  Write-Host 'Memoria'
  docker stats --no-stream --format '  {{.Name}}  {{.MemUsage}}' | Where-Object { $_ -match 'sgac-' }
} finally {
  Invoke-Compose start rabbitmq acceso
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
