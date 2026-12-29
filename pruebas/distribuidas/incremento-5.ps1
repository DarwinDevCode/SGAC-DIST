# Comprueba el concurso completo: comisión, citación, calificación, cierre, 350 resultados con sus avisos, corrección y actas por lotes con una y dos instancias.
# Crea un ambiente aparte (proyecto sgac-incremento5) y lo elimina al terminar: no toca el sistema en marcha. Tarda cerca de tres minutos.
# Uso: pruebas\distribuidas\incremento-5.ps1
#      pruebas\distribuidas\incremento-5.ps1 -Conservar    no elimina el ambiente
param([switch]$Conservar)
$env:COMPOSE_PROJECT_NAME = 'sgac-incremento5'
$env:PUERTO_HTTPS = '8943'
$env:PUERTO_HTTP = '8588'
$env:SGAC_PERFILES = 'demo'
$env:COMPOSE_PROFILES = ''
. "$PSScriptRoot\comun.ps1"
$base = 'https://localhost:8943'
$sel = '/api/v1/seleccion'

function Set-Comision([int]$Convocatoria) {
  $c = (Invoke-Api GET "/api/v1/convocatorias/$Convocatoria/comision").Cuerpo
  $quienes = 'Murillo', 'Paredes', 'Salazar'
  $i = 0
  $integrantes = @($c.cargos | ForEach-Object { $q = $quienes[$i++]; @{ idCargo = $_.id; idUsuario = @($c.candidatos | Where-Object { $_.nombre -match $q })[0].id } })
  Invoke-Api PUT "/api/v1/convocatorias/$Convocatoria/comision" @{ resolucion = @{ organo = 'Consejo Directivo'; numero = "PRUEBA-$Convocatoria"; fecha = (Get-Date).ToString('yyyy-MM-dd') }; integrantes = $integrantes }
}
# El calendario real toma semanas: la prueba mueve las fechas y admite las postulaciones directamente en su propia base
function Set-Forzado([string]$Sql) { $null = Get-Dato concurso "SET session_replication_role = replica; $Sql" }
function Stop-Inscripcion([int]$Convocatoria) { Set-Forzado "UPDATE seleccion.convocatoria SET inscripcion_desde = current_date - 10, inscripcion_hasta = current_date - 1, oposicion_prevista = current_date WHERE id_convocatoria = $Convocatoria" }
function Get-Rubro([string]$Modo, [string]$Literal) { [int](Get-Dato concurso "SELECT id_rubro FROM normativa.rubro JOIN normativa.componente_evaluacion USING (id_componente) WHERE modo_calificacion = '$Modo' AND literal = '$Literal'") }
function Get-Componente([string]$Modo) { [int](Get-Dato concurso "SELECT id_componente FROM normativa.componente_evaluacion WHERE modo_calificacion = '$Modo'") }
function New-Rubro([int]$Id, $Valor) { @{ idRubro = $Id; datos = @(@{ valor = $Valor }) } }
# Envía lo mismo dos veces a la vez, con dos personas, y devuelve los dos estados
function Send-ALaVez([string]$Metodo, [string]$Ruta, [string[]]$Personas, $Cuerpo) {
  [IO.File]::WriteAllText("$temporal\igual.json", (ConvertTo-Json -InputObject $Cuerpo -Depth 6), (New-Object Text.UTF8Encoding($false)))
  $p = @()
  foreach ($quien in $Personas) {
    if ($p.Count) { $p += '--next' }
    $p += @('-k', '-s', '-m', '20', '-X', $Metodo, '-H', "Authorization: Bearer $quien", '-H', 'Content-Type: application/json', '--data-binary', "@$temporal\igual.json", '-w', '%{http_code}\n', '-o', "$temporal\r$($p.Count).json", "$base$Ruta")
  }
  (@(& curl.exe -Z --parallel-immediate @p) | Sort-Object) -join ' '
}
# Pide todas las actas varias veces seguidas y espera a que se procesen. Devuelve cuántas por segundo
function Measure-Actas([int]$Convocatoria, [int]$Veces, [scriptblock]$Mientras) {
  $desde = Get-Dato concurso 'SELECT coalesce(max(id_evento), 0) FROM soporte.evento'
  $total = 0
  1..$Veces | ForEach-Object { $total += (Invoke-Api POST "$sel/convocatorias/$Convocatoria/actas").Cuerpo.cantidad }
  $hechas = "SELECT count(*) FROM soporte.evento e JOIN soporte.evento_recibido r USING (uid) WHERE e.tipo = 'acta.pedida' AND e.id_evento > $desde"
  if ($Mientras) { $null = Wait-Hasta { [int](Get-Dato concurso $hechas) -ge 10 } 30; & $Mientras }
  $listas = Wait-Hasta { [int](Get-Dato concurso $hechas) -eq $total } 120
  $segundos = [double]::Parse((Get-Dato concurso "SELECT extract(epoch FROM max(r.recibido_en) - min(e.creado_en)) FROM soporte.evento e JOIN soporte.evento_recibido r USING (uid) WHERE e.tipo = 'acta.pedida' AND e.id_evento > $desde"), [Globalization.CultureInfo]::InvariantCulture)
  [pscustomobject]@{ Total = $total; Listas = $listas; Segundos = [Math]::Round($segundos, 1); PorSegundo = [Math]::Round($total / [Math]::Max($segundos, 0.1), 1) }
}

try {
  Write-Host 'Preparación del ambiente'
  Invoke-Compose up -d --wait
  $coordinador = Get-Token 'jorge.salazar@uteq.edu.ec'
  $presidente = Get-Token 'alonso.murillo@uteq.edu.ec'
  $laura = Get-Token 'laura.paredes@uteq.edu.ec'
  $maria = Get-Token 'maria.rios@uteq.edu.ec'
  $carlos = Get-Token 'carlos.andrade@uteq.edu.ec'
  $script:token = $coordinador
  $convocatoria = New-Convocatoria
  $detalle = (Invoke-Api GET "/api/v1/convocatorias/$($convocatoria.id)").Cuerpo
  $oferta = $detalle.ofertas[0].id
  $vacia = $detalle.ofertas[1].id
  $r = Set-Comision $convocatoria.id
  Assert-Que 'El coordinador registra la comisión' ($r.Estado -eq 200) "$($r.Estado) $($r.Cuerpo.detail)"
  [IO.File]::WriteAllText("$temporal\bueno.pdf", '%PDF-1.4 documento de prueba')
  $tipos = @($detalle.version.documentos | Where-Object { $_.obligatorio } | ForEach-Object { $_.id })
  $ids = @()
  foreach ($quien in $maria, $carlos) {
    $script:token = $quien
    $carrera = (Invoke-Api GET "/api/v1/postulaciones/condiciones?idConvocatoria=$($convocatoria.id)").Cuerpo.carreras[0].id
    $ids += (Invoke-Api POST '/api/v1/postulaciones' $null (Get-Envio 'a' $oferta $carrera $tipos)).Cuerpo.id
  }
  Set-Forzado "UPDATE seleccion.postulacion SET estado = 'ADMITIDA' WHERE id_oferta = $oferta"
  Stop-Inscripcion $convocatoria.id

  Write-Host 'Citación y calificación'
  $dia = (Get-Date).AddDays(12).ToString('yyyy-MM-dd')
  $citas = @(@{ idPostulacion = $ids[0]; tema = 'Herencia'; lugar = 'Aula 1'; fechaHora = "$($dia)T09:00:00-05:00" }, @{ idPostulacion = $ids[1]; tema = 'Polimorfismo'; lugar = 'Aula 1'; fechaHora = "$($dia)T10:00:00-05:00" })
  $script:token = $laura
  $r = Invoke-Api PUT "$sel/ofertas/$oferta/citaciones" $citas
  Assert-Que 'La comisión cita a la oposición' ($r.Estado -eq 204) "$($r.Estado) $($r.Cuerpo.detail) $($r.Cuerpo.errores)"
  $script:token = $maria
  Assert-Que 'La estudiante recibe la citación' (Wait-Hasta { @((Invoke-Api GET '/api/v1/avisos').Cuerpo.contenido | Where-Object { $_.mensaje -match 'Herencia|Aula 1' }).Count -eq 1 })
  $script:token = $coordinador
  Set-Forzado "UPDATE seleccion.oposicion SET citado_en = now() - interval '10 days', fecha_hora = now() - interval '1 hour'"
  $meritos = Get-Componente 'UNICA'; $oposicion = Get-Componente 'PROMEDIO'
  $ma = Get-Rubro 'UNICA' 'a'; $mb = Get-Rubro 'UNICA' 'b'
  $oa = Get-Rubro 'PROMEDIO' 'a'; $ob = Get-Rubro 'PROMEDIO' 'b'; $oc = Get-Rubro 'PROMEDIO' 'c'
  $estados = @()
  $script:token = $presidente
  $estados += (Invoke-Api PUT "$sel/postulaciones/$($ids[0])/calificaciones/$meritos" @((New-Rubro $ma '9'), (New-Rubro $mb '9.5'))).Estado
  $estados += (Invoke-Api PUT "$sel/postulaciones/$($ids[1])/calificaciones/$meritos" @((New-Rubro $ma '8'), (New-Rubro $mb '8.5'))).Estado
  foreach ($quien in $presidente, $laura, $coordinador) {
    $script:token = $quien
    $estados += (Invoke-Api PUT "$sel/postulaciones/$($ids[0])/calificaciones/$oposicion" @((New-Rubro $oa '9'), (New-Rubro $ob '4'), (New-Rubro $oc '4'))).Estado
    $estados += (Invoke-Api PUT "$sel/postulaciones/$($ids[1])/calificaciones/$oposicion" @((New-Rubro $oa '7'), (New-Rubro $ob '3'), (New-Rubro $oc '3'))).Estado
  }
  Assert-Que 'La comisión califica méritos y oposición' (-not ($estados | Where-Object { $_ -ne 200 })) ($estados -join ' ')
  $script:token = $maria
  $r = (Invoke-Api GET "/api/v1/postulaciones/$($ids[0])").Cuerpo
  Assert-Que 'El estudiante todavía no ve su resultado' ($r.estado -eq 'ADMITIDA' -and -not $r.resultado) $r.estado

  Write-Host 'Cierre, con dos integrantes a la vez'
  $script:token = $presidente
  $previo = (Invoke-Api GET "$sel/ofertas/$oferta/cierre").Cuerpo
  $r = Send-ALaVez POST "$sel/ofertas/$oferta/cierre" @($presidente, $laura) @{ orden = $ids; desempates = @() }
  Assert-Que 'Un solo cierre se registra' ($r -eq '200 409') "$r $($previo.pendientes)"
  $r = Invoke-Api POST "$sel/ofertas/$vacia/cierre" @{ orden = @(); desempates = @() }
  Assert-Que 'Una asignatura sin postulantes queda desierta' ($r.Estado -eq 200 -and $r.Cuerpo.estado -eq 'DESIERTA') "$($r.Estado) $($r.Cuerpo.detail)"
  Assert-Que 'El acta se genera sola' (Wait-Hasta { (Invoke-Api GET "$sel/ofertas/$oferta/acta").Cuerpo -match '^%PDF' } 30)

  Write-Host 'Un concurso con 35 asignaturas y 350 personas calificadas'
  $null = Get-Dato acceso @"
WITH n AS (INSERT INTO seguridad.usuario (cedula, nombres, apellidos, correo, clave_hash, estado)
  SELECT 'CARGA' || i, 'Persona ' || i, 'De Prueba', 'carga' || i || '@uteq.edu.ec', m.clave_hash, 'ACTIVO' FROM generate_series(1, 350) i, seguridad.usuario m WHERE m.correo = 'maria.rios@uteq.edu.ec' RETURNING id_usuario),
r AS (INSERT INTO seguridad.usuario_rol (id_usuario, id_rol) SELECT id_usuario, id_rol FROM n, seguridad.rol WHERE codigo = 'ESTUDIANTE'),
e AS (INSERT INTO academico.estudiante (id_estudiante) SELECT id_usuario FROM n),
a AS (INSERT INTO academico.asignatura (id_carrera, codigo, nombre, nivel) SELECT id_carrera, 'CARGA-' || i, 'Asignatura de prueba ' || i, 1 FROM generate_series(1, 35) i, academico.carrera WHERE codigo = 'SOF' RETURNING id_asignatura)
INSERT INTO academico.responsable_asignatura (id_asignatura, id_periodo, id_docente)
  SELECT id_asignatura, $($detalle.idPeriodo), u.id_usuario FROM a, seguridad.usuario u WHERE u.correo = 'laura.paredes@uteq.edu.ec'
"@
  $script:token = Get-Token 'marco.cedeno@uteq.edu.ec'
  $null = Invoke-Api POST '/api/v1/mantenimiento/republicacion'
  $null = Wait-Hasta { [int](Get-Dato concurso 'SELECT count(*) FROM academico.estudiante') -ge 350 -and [int](Get-Dato concurso "SELECT count(*) FROM academico.responsable_asignatura JOIN academico.asignatura USING (id_asignatura) WHERE codigo LIKE 'CARGA-%'") -eq 35 } 90
  $script:token = $coordinador
  $grande = New-Convocatoria 35 2
  $r = Set-Comision $grande.id
  Stop-Inscripcion $grande.id
  Set-Forzado @"
WITH o AS (SELECT id_oferta, row_number() OVER (ORDER BY id_oferta) - 1 AS n FROM seleccion.oferta WHERE id_convocatoria = $($grande.id)),
e AS (SELECT id_usuario, row_number() OVER (ORDER BY id_usuario) - 1 AS n FROM seguridad.usuario WHERE correo LIKE 'carga%'),
p AS (INSERT INTO seleccion.postulacion (id_oferta, id_estudiante, id_carrera, semestre, porcentaje_malla, calificacion_asignatura, horas_disponibles, estado)
  SELECT id_oferta, id_usuario, $($grande.idCarrera), 6, 60, 9, 10, CASE WHEN e.n % 10 = 0 THEN 'GANADORA' ELSE 'NO_GANADORA' END FROM e JOIN o ON o.n = e.n / 10 RETURNING id_postulacion, id_oferta)
INSERT INTO seleccion.resultado (id_postulacion, puntaje_total, posicion) SELECT id_postulacion, 40 - row_number() OVER w, row_number() OVER w FROM p WINDOW w AS (PARTITION BY id_oferta ORDER BY id_postulacion);
UPDATE seleccion.oferta SET estado = 'CONSOLIDADA', consolidada_en = now(), id_consolidada_por = (SELECT id_usuario FROM seguridad.usuario WHERE correo = 'alonso.murillo@uteq.edu.ec') WHERE id_convocatoria = $($grande.id);
"@
  $resolucion = @{ resolucion = @{ organo = 'Consejo Directivo'; numero = 'PRUEBA-R'; fecha = (Get-Date).ToString('yyyy-MM-dd') } }
  Invoke-Compose stop ayudantias
  $reloj = [Diagnostics.Stopwatch]::StartNew()
  $r = Invoke-Api POST "/api/v1/convocatorias/$($grande.id)/resultados" $resolucion
  Assert-Que "Se publican los 350 resultados ($($r.Segundos) s)" ($r.Estado -eq 200 -and $r.Segundos -lt 3) "$($r.Estado) $($r.Cuerpo.detail)"
  $avisos = "SELECT count(*) || ' ' || count(DISTINCT id_usuario) FROM soporte.aviso JOIN seguridad.usuario USING (id_usuario) WHERE correo LIKE 'carga%'"
  Assert-Que 'Cada persona recibe un aviso' (Wait-Hasta { (Get-Dato avisos $avisos) -eq '350 350' } 60) (Get-Dato avisos $avisos)
  Write-Host "         Los 350 avisos quedaron listos en $([Math]::Round($reloj.Elapsed.TotalSeconds, 1)) s"
  $r = Send-ALaVez POST "/api/v1/convocatorias/$($convocatoria.id)/resultados" @($coordinador, $coordinador) $resolucion
  Assert-Que 'Publicar dos veces a la vez se registra una sola' ($r -eq '200 409') $r
  Invoke-Compose start ayudantias
  $copia = "SELECT count(*) || ' ' || count(*) FILTER (WHERE p.estado = 'GANADORA') FROM seleccion.resultado JOIN seleccion.postulacion p USING (id_postulacion)"
  Assert-Que 'Ayudantías estaba detenido y al volver recibe los 352 resultados' (Wait-Hasta { (Get-Dato ayudantias $copia) -eq '352 36' } 60) (Get-Dato ayudantias $copia)
  $script:token = Get-Token 'marco.cedeno@uteq.edu.ec'
  $r = Invoke-Api POST '/api/v1/convocatorias/resultados/republicacion'
  Start-Sleep 5
  Assert-Que 'Enviarlos de nuevo no repite avisos' ($r.Cuerpo.eventos -eq 2 -and (Get-Dato avisos $avisos) -eq '350 350') (Get-Dato avisos $avisos)
  $script:token = $maria
  $r = (Invoke-Api GET "/api/v1/postulaciones/$($ids[0])").Cuerpo
  Assert-Que 'La estudiante ve que ganó' ($r.estado -eq 'GANADORA' -and $r.resultado.posicion -eq 1) $r.estado

  Write-Host 'Corrección después de publicar, con dos integrantes a la vez'
  $correccion = @{ idComponente = $meritos; rubros = @((New-Rubro $ma '8.6'), (New-Rubro $mb '9.5')); motivo = 'La nota se copió mal del historial.'; orden = $ids; desempates = @()
    resolucion = @{ organo = 'Consejo Directivo'; numero = 'PRUEBA-K'; fecha = (Get-Date).ToString('yyyy-MM-dd') } }
  $anterior = Get-Dato concurso "SELECT puntaje_total FROM seleccion.resultado WHERE id_postulacion = $($ids[0])"
  $r = Send-ALaVez POST "$sel/postulaciones/$($ids[0])/correcciones" @($presidente, $laura) $correccion
  Assert-Que 'Una sola corrección se registra' ($r -eq '200 409') $r
  $nuevo = Get-Dato concurso "SELECT puntaje_total FROM seleccion.resultado WHERE id_postulacion = $($ids[0])"
  Assert-Que "Ayudantías recibe el nuevo puntaje ($anterior a $nuevo)" ($nuevo -ne $anterior -and (Wait-Hasta { [decimal](Get-Dato ayudantias "SELECT puntaje_total FROM seleccion.resultado WHERE id_postulacion = $($ids[0])") -eq [decimal]$nuevo } 30))
  $corregidos = "SELECT string_agg(split_part(u.correo, '@', 1), ' ') FROM soporte.aviso JOIN seguridad.usuario u USING (id_usuario) WHERE titulo LIKE 'Se corrigió tu resultado%'"
  Assert-Que 'Solo recibe un aviso la persona a quien le cambió el resultado' (Wait-Hasta { (Get-Dato avisos $corregidos) -eq 'maria.rios' } 30) (Get-Dato avisos $corregidos)

  Write-Host 'Actas por lotes'
  $script:token = $coordinador
  $null = Measure-Actas $grande.id 2
  $dos = Measure-Actas $grande.id 6
  Assert-Que "Dos instancias: $($dos.Total) actas en $($dos.Segundos) s ($($dos.PorSegundo) por segundo)" $dos.Listas
  $instancias = @(docker compose ps -q concurso)
  $caida = Measure-Actas $grande.id 6 { $null = docker kill $instancias[1] }
  Assert-Que "Una instancia termina a la fuerza a mitad del lote y las $($caida.Total) se completan" $caida.Listas
  $una = Measure-Actas $grande.id 6
  Assert-Que "Una instancia: $($una.Total) actas en $($una.Segundos) s ($($una.PorSegundo) por segundo)" $una.Listas
  $null = docker start $instancias[1]
  $porOferta = Get-Dato concurso "SELECT count(*) || ' ' || count(DISTINCT split_part(clave, '/', 2)) FROM soporte.archivo WHERE clave LIKE 'actas/%'"
  Assert-Que 'Queda una sola acta por asignatura' ($porOferta -eq '37 37') $porOferta
  $enBase = @((Get-Dato concurso "SELECT clave || ' ' || tamano_bytes FROM soporte.archivo WHERE clave LIKE 'actas/%'") -split "`n")
  $enDisco = @(docker compose exec -T -w /archivos concurso find actas -type f -exec stat -c '%n %s' '{}' ';')
  Assert-Que 'Cada acta registrada está completa en disco' (-not ($enBase | Where-Object { $enDisco -notcontains $_ }))
  Write-Host "         Archivos sin registro por la instancia que terminó: $(@($enDisco | Where-Object { $enBase -notcontains $_ }).Count)"
  Test-Descartes
} finally {
  # Solo elimina el ambiente de la prueba
  if ($env:COMPOSE_PROJECT_NAME -eq 'sgac-incremento5' -and -not $Conservar) { Invoke-Compose down -v }
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
  'COMPOSE_PROJECT_NAME', 'PUERTO_HTTPS', 'PUERTO_HTTP', 'SGAC_PERFILES', 'COMPOSE_PROFILES' | ForEach-Object { Remove-Item "env:$_" -ErrorAction SilentlyContinue }
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
