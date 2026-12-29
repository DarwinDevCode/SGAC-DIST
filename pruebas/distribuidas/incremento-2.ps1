# Comprueba las convocatorias entre servicios reales: permisos, Concurso detenido y cambio de carrera de una asignatura ofertada.
# Usa datos ficticios. Detiene y reanuda RabbitMQ y Concurso de este proyecto y al final borra lo que creó. Tarda cerca de un minuto.
. "$PSScriptRoot\comun.ps1"
$creadas = New-Object Collections.Generic.List[int]
$hoy = Get-Date

function Get-Edicion([int]$Revision, [int]$Periodo, [int]$Asignatura, [int]$Modalidad) {
  @{ tipo = 'EXTRAORDINARIA'; idPeriodo = $Periodo; inscripcionDesde = $hoy.ToString('yyyy-MM-dd'); inscripcionHasta = $hoy.AddDays(7).ToString('yyyy-MM-dd')
     oposicionPrevista = $hoy.AddDays(20).ToString('yyyy-MM-dd'); calendario = @(); revision = $Revision
     ofertas = @(@{ idAsignatura = $Asignatura; idModalidad = $Modalidad; horasSemanales = 5; cupos = 1 }) }
}

# Una convocatoria publicada no se puede borrar desde el sistema. Aquí se borran solo las que creó esta prueba
function Remove-Convocatorias {
  if (-not $creadas.Count) { return }
  $ids = $creadas -join ','
  $claves = (Get-Dato concurso "SELECT clave FROM soporte.archivo JOIN seleccion.convocatoria ON id_archivo = id_archivo_bases WHERE id_convocatoria IN ($ids)") -split "`n"
  $null = Get-Dato concurso "SET session_replication_role = replica; WITH c AS (DELETE FROM seleccion.convocatoria WHERE id_convocatoria IN ($ids) RETURNING id_archivo_bases), o AS (DELETE FROM seleccion.oferta WHERE id_convocatoria IN ($ids)), m AS (DELETE FROM seleccion.modificacion_convocatoria WHERE id_convocatoria IN ($ids)) DELETE FROM soporte.archivo WHERE id_archivo IN (SELECT id_archivo_bases FROM c)"
  foreach ($clave in $claves) { if ($clave -match '^bases/[0-9a-f-]{36}$') { docker compose exec -T concurso rm -f "/archivos/$clave" } }
  $creadas.Clear()
}

try {
  Write-Host 'Preparación'
  $admin = Get-Token 'marco.cedeno@uteq.edu.ec'
  $coordinador = Get-Token 'jorge.salazar@uteq.edu.ec'
  $otroCoordinador = Get-Token 'irene.bravo@uteq.edu.ec'
  $estudiante = Get-Token 'maria.rios@uteq.edu.ec'
  $script:token = $admin
  $asignatura = (Invoke-Api GET '/api/v1/asignaturas').Cuerpo | Where-Object { $_.codigo -eq 'SOF-201' }
  $software = $asignatura.idCarrera
  $telematica = ((Invoke-Api GET '/api/v1/carreras').Cuerpo | Where-Object { $_.codigo -eq 'TEL' }).id
  function Set-Carrera([int]$Carrera) {
    $script:token = $admin
    Invoke-Api PUT "/api/v1/asignaturas/$($asignatura.id)" @{ idCarrera = $Carrera; codigo = $asignatura.codigo; nombre = $asignatura.nombre; nivel = $asignatura.nivel }
  }
  $null = Invoke-Api POST '/api/v1/mantenimiento/republicacion'
  Assert-Que 'Concurso tiene la copia de los catálogos' (Wait-Hasta { (Get-Dato concurso "SELECT id_carrera FROM academico.asignatura WHERE id_asignatura = $($asignatura.id)") -eq "$software" })
  $script:token = $coordinador
  $opciones = (Invoke-Api GET '/api/v1/convocatorias/opciones').Cuerpo
  $periodo = ($opciones.periodos | Where-Object { $_.vigente }).id
  $modalidad = $opciones.version.modalidades[0].id
  function New-Borrador {
    $script:token = $coordinador
    $r = Invoke-Api POST '/api/v1/convocatorias' (Get-Edicion 0 $periodo $asignatura.id $modalidad)
    if ($r.Estado -eq 201) { $creadas.Add($r.Cuerpo.id) }
    $r
  }

  Write-Host 'Publicación'
  $b = New-Borrador
  Assert-Que 'El coordinador guarda un borrador' ($b.Estado -eq 201) $b.Estado
  $ruta = "/api/v1/convocatorias/$($b.Cuerpo.id)"
  $r = Invoke-Api POST "$ruta/publicacion" (Get-Edicion $b.Cuerpo.revision $periodo $asignatura.id $modalidad)
  Assert-Que 'No se publica sin las bases, y se dice que faltan' ($r.Estado -eq 400 -and $r.Cuerpo.errores.bases) $r.Estado
  [IO.File]::WriteAllText("$temporal\bases.pdf", '%PDF-1.4 bases de prueba')
  $r = Invoke-Api PUT "$ruta/bases" $null @('-F', "archivo=@$temporal\bases.pdf;type=application/pdf")
  Assert-Que 'Las bases llegan a Concurso a través de Nginx y del gateway' ($r.Estado -eq 200) $r.Estado
  $script:token = $estudiante
  Assert-Que 'El estudiante no ve el borrador' ((Invoke-Api GET $ruta).Estado -eq 404)
  $script:token = $coordinador
  $r = Invoke-Api POST "$ruta/publicacion" (Get-Edicion $r.Cuerpo.revision $periodo $asignatura.id $modalidad)
  Assert-Que 'Se publica completa' ($r.Estado -eq 200 -and $r.Cuerpo.etapa -eq 'INSCRIPCION_ABIERTA') $r.Estado
  $script:token = $estudiante
  Assert-Que 'El estudiante la consulta' ((Invoke-Api GET $ruta).Estado -eq 200)
  Assert-Que 'El estudiante descarga las bases' ((Invoke-Api GET "$ruta/bases").Cuerpo -match '^%PDF')
  $script:token = $otroCoordinador
  Assert-Que 'El coordinador de otra carrera no la ve' ((Invoke-Api GET $ruta).Estado -eq 404)

  Write-Host 'Cambio de carrera con ofertas'
  $r = Set-Carrera $telematica
  Assert-Que 'Se rechaza con una convocatoria publicada' ($r.Estado -eq 409) $r.Estado
  $null = Get-Dato concurso "WITH m AS (INSERT INTO seleccion.modificacion_convocatoria (id_convocatoria, tipo, motivo, id_autor) SELECT $($b.Cuerpo.id), 'RETIRO', 'Prueba', min(id_usuario) FROM seguridad.usuario RETURNING id_modificacion) UPDATE seleccion.oferta SET estado = 'RETIRADA', id_modificacion_retiro = m.id_modificacion FROM m WHERE id_convocatoria = $($b.Cuerpo.id)"
  Assert-Que 'Se rechaza con la oferta retirada' ((Set-Carrera $telematica).Estado -eq 409 -and (Get-Dato concurso "SELECT estado FROM seleccion.oferta WHERE id_convocatoria = $($b.Cuerpo.id)") -eq 'RETIRADA')
  $null = Remove-Convocatorias
  $b = New-Borrador
  Assert-Que 'Se rechaza con la oferta en un borrador' ((Set-Carrera $telematica).Estado -eq 409)
  $script:token = $coordinador
  $r = Invoke-Api DELETE "/api/v1/convocatorias/$($b.Cuerpo.id)"
  Assert-Que 'Se descarta el borrador' ($r.Estado -eq 204) $r.Estado
  Assert-Que 'Sin ofertas, se permite' ((Set-Carrera $telematica).Estado -eq 200)
  $null = Set-Carrera $software
  Assert-Que 'Concurso recibe los dos cambios' (Wait-Hasta { (Get-Dato acceso 'SELECT count(*) FROM soporte.evento WHERE procesado_en IS NULL') -eq '0' -and (Get-Dato concurso "SELECT id_carrera FROM academico.asignatura WHERE id_asignatura = $($asignatura.id)") -eq "$software" })

  Write-Host 'Concurso detenido'
  Invoke-Compose stop concurso
  $r = Set-Carrera $telematica
  Assert-Que 'El cambio de carrera se rechaza porque no se puede comprobar' ($r.Estado -eq 503 -and $r.Cuerpo.detail -match 'No se pudo comprobar') "$($r.Estado) $($r.Cuerpo.detail)"
  Assert-Que "Responde sin hacer esperar ($($r.Segundos) s)" ($r.Segundos -lt 5)
  $r = Invoke-Api PUT "/api/v1/asignaturas/$($asignatura.id)" @{ idCarrera = $software; codigo = $asignatura.codigo; nombre = $asignatura.nombre; nivel = $asignatura.nivel }
  Assert-Que 'Lo demás de la asignatura sí se puede editar' ($r.Estado -eq 200) $r.Estado
  $script:token = $estudiante
  $r = Invoke-Api GET '/api/v1/convocatorias'
  Assert-Que 'El estudiante recibe un mensaje claro' ($r.Estado -eq 503 -and $r.Cuerpo.detail -match 'no está disponible') $r.Estado
  Invoke-Compose start concurso
  Assert-Que 'Al reanudarlo, vuelve a atender' (Wait-Hasta { (Invoke-Api GET '/api/v1/convocatorias').Estado -eq 200 } 60)

  Write-Host 'RabbitMQ detenido: cambia la carrera sin ofertas y luego se oferta'
  $script:token = $admin
  # Tras los errores anteriores, Acceso deja de consultar a Concurso unos segundos
  Invoke-Compose stop rabbitmq
  Assert-Que 'Acceso permite el cambio' (Wait-Hasta { (Set-Carrera $telematica).Estado -eq 200 } 40)
  $b = New-Borrador
  Assert-Que 'Concurso todavía no lo sabe y acepta la oferta' ($b.Estado -eq 201) $b.Estado
  $oferta = "SELECT o::text FROM seleccion.oferta o WHERE id_convocatoria = $($b.Cuerpo.id)"
  $antes = Get-Dato concurso $oferta
  Invoke-Compose start rabbitmq
  $avisos = "FROM soporte.aviso WHERE mensaje LIKE '%$($asignatura.nombre)%$($b.Cuerpo.nombre)%Ingeniería de Software%'"
  $administradores = Get-Dato acceso "SELECT count(DISTINCT id_usuario) FROM seguridad.usuario JOIN seguridad.usuario_rol USING (id_usuario) JOIN seguridad.rol USING (id_rol) WHERE codigo = 'ADMINISTRADOR' AND estado = 'ACTIVO' AND hasta IS NULL"
  $llego = Wait-Hasta { (Get-Dato avisos "SELECT count(*) $avisos") -eq $administradores } 75
  Assert-Que "Al reanudarlo, cada administrador ($administradores) tiene un aviso con la asignatura, la convocatoria y la carrera" $llego (Get-Dato avisos "SELECT count(*) $avisos")
  Assert-Que 'La oferta sigue igual' ((Get-Dato concurso $oferta) -eq $antes)
  $script:token = $admin
  $null = Invoke-Api POST '/api/v1/mantenimiento/republicacion'
  $null = Wait-Hasta { (Get-Dato acceso 'SELECT count(*) FROM soporte.evento WHERE procesado_en IS NULL') -eq '0' }
  Start-Sleep 2
  Assert-Que 'Repetir el evento no crea otro aviso' ((Get-Dato avisos "SELECT count(*) $avisos") -eq $administradores)
  $descartes = docker compose exec -T rabbitmq rabbitmqctl list_queues -q name messages | Where-Object { $_ -match 'descartes' }
  Assert-Que 'Las colas de descartes están vacías' (-not ($descartes | Where-Object { $_ -notmatch '\s0$' })) ($descartes -join '; ')
} finally {
  Invoke-Compose start rabbitmq concurso
  if ($avisos) { $null = Get-Dato avisos "DELETE $avisos" }
  $null = Remove-Convocatorias
  if ($telematica) { $null = Wait-Hasta { (Set-Carrera $software).Estado -eq 200 } 40 }
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
