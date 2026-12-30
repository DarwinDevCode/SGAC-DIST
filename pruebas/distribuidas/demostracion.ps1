# Demostración distribuida: provoca cada situación en el sistema en marcha y muestra la evidencia. La guía está en docs\DEMOSTRACION.md.
# Usa datos ficticios, detiene y reanuda partes de este proyecto y al final borra lo que creó. No toca otros contenedores.
# Uso: pruebas\distribuidas\demostracion.ps1              espera Entrar antes de cada paso
#      pruebas\distribuidas\demostracion.ps1 -Seguido     sin esperar (unos dos minutos)
param([switch]$Seguido)
. "$PSScriptRoot\comun.ps1"
$paso = 0
function Show-Paso([string]$Titulo) {
  $script:paso++
  Write-Host "`n$($script:paso). $Titulo" -ForegroundColor Cyan
  if (-not $Seguido) { $null = Read-Host '   Entrar para continuar' }
}
function Show-Evidencia([string]$Texto) { Write-Host "         $Texto" -ForegroundColor DarkGray }

try {
  $marco = Get-Token 'marco.cedeno@uteq.edu.ec'
  $jorge = Get-Token 'jorge.salazar@uteq.edu.ec'
  $maria = Get-Token 'maria.rios@uteq.edu.ec'

  Show-Paso 'Cada servicio tiene su base y nadie más llega a ella'
  docker compose ps --format '{{.Service}}  {{.Status}}' | Sort-Object | ForEach-Object { Show-Evidencia $_ }
  docker compose exec -T concurso sh -c 'getent hosts bd-ayudantias bd-acceso bd-avisos' | Out-Null
  Assert-Que 'Concurso no encuentra las bases de los demás servicios' ($LASTEXITCODE -ne 0)
  docker compose exec -T concurso sh -c 'test -e /privada/privada.pem' | Out-Null
  Assert-Que 'Concurso no tiene la clave que firma las sesiones: solo puede comprobarlas' ($LASTEXITCODE -ne 0)

  Show-Paso 'Una entrada única: sin sesión no se pasa y lo interno no existe desde fuera'
  $script:token = ''
  Assert-Que 'Sin sesión responde 401' ((Invoke-Api GET '/api/v1/convocatorias').Estado -eq 401)
  $script:token = $marco
  Assert-Que 'Las rutas internas responden 404' ((Invoke-Api GET '/api/interno/personas/1').Estado -eq 404)

  Show-Paso 'Una misma traza sigue la solicitud y el evento que provoca'
  $rosa = (Invoke-Api GET '/api/v1/cuentas?texto=rosa.villamar').Cuerpo.contenido[0]
  function Set-Nombre([string]$Nombres) { Invoke-Api PUT "/api/v1/cuentas/$($rosa.id)" @{ cedula = $rosa.cedula; nombres = $Nombres; apellidos = $rosa.apellidos; correo = $rosa.correo } }
  function Get-NombreEnAvisos { Get-Dato avisos "SELECT nombres FROM seguridad.usuario WHERE id_usuario = $($rosa.id)" }
  $null = Set-Nombre 'Rosa Isabel'
  $traza = $script:traza
  Show-Evidencia "X-Traza: $traza"
  foreach ($servicio in 'web', 'gateway', 'acceso', 'avisos') {
    Assert-Que "Está en los registros de $servicio" ($traza -and (Wait-Hasta { (docker compose logs --since 1m $servicio) -match $traza } 10))
  }

  Show-Paso 'RabbitMQ se detiene: el cambio se guarda y el mensaje espera'
  Invoke-Compose stop rabbitmq
  Assert-Que 'La cuenta se modifica igual' ((Set-Nombre 'Rosa Luz').Estado -eq 200)
  Show-Evidencia "Mensajes en la bandeja de salida de Acceso: $(Get-Dato acceso 'SELECT count(*) FROM soporte.evento WHERE procesado_en IS NULL')"
  Assert-Que 'Avisos conserva el nombre anterior: consistencia eventual' ((Get-NombreEnAvisos) -eq 'Rosa Isabel')
  Invoke-Compose start rabbitmq
  $reloj = [Diagnostics.Stopwatch]::StartNew()
  Assert-Que 'Al volver, el cambio llega solo' (Wait-Hasta { (Get-NombreEnAvisos) -eq 'Rosa Luz' } 70)
  Show-Evidencia "Tardó $([int]$reloj.Elapsed.TotalSeconds) s desde que se reanudó"

  Show-Paso 'Los mensajes repetidos no duplican nada'
  $antes = Get-Dato avisos 'SELECT count(*) FROM seguridad.usuario'
  1..2 | ForEach-Object { $null = Invoke-Api POST '/api/v1/mantenimiento/republicacion' }
  $null = Wait-Hasta { (Get-Dato acceso 'SELECT count(*) FROM soporte.evento WHERE procesado_en IS NULL') -eq '0' }
  Start-Sleep 2
  Assert-Que "Se envió todo dos veces y siguen siendo $antes personas" ((Get-Dato avisos 'SELECT count(*) FROM seguridad.usuario') -eq $antes)

  Show-Paso 'Un mensaje defectuoso se aparta y los siguientes se procesan'
  $cola = { [int]((docker compose exec -T rabbitmq rabbitmqctl list_queues -q name messages | Where-Object { $_ -match '^sgac\.avisos\.descartes\s' }) -replace '\D+', '') }
  if ((& $cola) -eq 0) {
    $null = docker compose exec -T rabbitmq sh -c 'rabbitmqadmin --non-interactive -u "$RABBITMQ_DEFAULT_USER" -p "$RABBITMQ_DEFAULT_PASS" publish message -e sgac.eventos -k documento.observado -m invalido'
    Assert-Que 'Pasa a la cola de descartes' (Wait-Hasta { (& $cola) -eq 1 } 30)
    $null = Set-Nombre 'Rosa Elena'
    Assert-Que 'El mensaje siguiente llega' (Wait-Hasta { (Get-NombreEnAvisos) -eq 'Rosa Elena' })
    $null = docker compose exec -T rabbitmq rabbitmqctl purge_queue sgac.avisos.descartes
  } else { Write-Host '  La cola de descartes ya tenía mensajes: revísalos antes de repetir este paso' -ForegroundColor Yellow }

  Show-Paso 'Un servicio caído no arrastra a los demás'
  Invoke-Compose stop ayudantias
  $script:token = $jorge
  $tiempos = 1..12 | ForEach-Object { $r = Invoke-Api GET '/api/v1/ayudantias'; $r.Segundos }
  Assert-Que 'Ayudantías responde 503 con un mensaje claro' ($r.Estado -eq 503 -and $r.Cuerpo.detail -match 'no está disponible') $r.Estado
  Show-Evidencia "Primera respuesta: $([int]($tiempos[0] * 1000)) ms. Con el circuito abierto: $([int]($tiempos[-1] * 1000)) ms"
  Assert-Que 'Las convocatorias siguen funcionando' ((Invoke-Api GET '/api/v1/convocatorias').Estado -eq 200)
  Invoke-Compose start ayudantias
  Assert-Que 'Al volver, atiende de nuevo sin intervenir' (Wait-Hasta { (Invoke-Api GET '/api/v1/ayudantias').Estado -eq 200 } 60)

  Show-Paso 'Dos envíos a la vez: la regla se cumple en una sola transacción'
  $c = New-Convocatoria 1
  [IO.File]::WriteAllText("$temporal\bueno.pdf", '%PDF-1.4 documento de prueba')
  $script:token = $maria
  $carrera = (Invoke-Api GET "/api/v1/postulaciones/condiciones?idConvocatoria=$($c.id)").Cuerpo.carreras[0].id
  $envio = Get-Envio 'a' $c.ofertas[0].id $carrera @($c.version.documentos | Where-Object { $_.obligatorio } | ForEach-Object { $_.id })
  $p = @()
  foreach ($x in 0, 1) {
    if ($x) { $p += '--next' }
    $p += @('-k', '-s', '-m', '20', '-H', "Authorization: Bearer $maria") + $envio + @('-w', '%{http_code}\n', '-o', "$temporal\p$x.json", "$base/api/v1/postulaciones")
  }
  $estados = (@(& curl.exe -Z --parallel-immediate @p) | Sort-Object) -join ' '
  Show-Evidencia "Respuestas: $estados"
  Assert-Que 'Una se registra y la otra se rechaza (RN-04)' ($estados -eq '201 409')

  Show-Paso 'Una instancia de Concurso termina a la fuerza mientras se consulta'
  $instancias = @(docker compose ps -q concurso)
  $null = docker kill $instancias[0]
  $codigos = 1..60 | ForEach-Object { (Invoke-Api GET "/api/v1/convocatorias/$($c.id)").Estado }
  Assert-Que '60 consultas seguidas sin un solo error' (@($codigos | Where-Object { $_ -ne 200 }).Count -eq 0) ($codigos -join ' ')
  $null = docker start $instancias[0]
  Assert-Que 'La instancia vuelve sola al reparto' (Wait-Hasta { (docker inspect -f '{{.State.Health.Status}}' $instancias[0]) -eq 'healthy' } 60)

  $script:token = $marco
  $null = Set-Nombre $rosa.nombres
} finally {
  Invoke-Compose start rabbitmq ayudantias
  if ($instancias) { $null = docker start @instancias }
  Remove-Convocatorias
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
}
if ($script:fallas) { Write-Host "`n$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host "`nTodo bien. Los documentos por lotes y la réplica de datos se muestran con incremento-5.ps1 y replica.ps1." -ForegroundColor Green
