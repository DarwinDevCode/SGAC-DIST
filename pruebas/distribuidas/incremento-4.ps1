# Comprueba la admisión y los avisos: Avisos detenido mientras se trabaja, un aviso por cada cambio, retiro de una asignatura y alerta a los administradores.
# Usa datos ficticios. Vuelve a crear Concurso, detiene y reanuda Avisos, y al final borra lo que creó. Tarda cerca de dos minutos.
. "$PSScriptRoot\comun.ps1"
$revision = '/api/v1/revision/postulaciones'
$inicio = Get-Dato concurso 'SELECT coalesce(max(id_evento), 0) FROM soporte.evento'

# La coma conserva la lista aunque tenga un solo aviso
function Get-Avisos([string]$Quien) { $script:token = $Quien; , @((Invoke-Api GET '/api/v1/avisos?tamano=100').Cuerpo.contenido | Where-Object { $_ }) }
function Get-Alertas { @((Get-Dato concurso "SELECT datos->'datos'->>'problema' FROM soporte.evento WHERE tipo = 'alerta.operacion' AND id_evento > $inicio") -split "`n" | Where-Object { $_ }) }

try {
  Write-Host 'Preparación'
  if ((Get-Dato concurso "SELECT count(*) FROM soporte.evento WHERE tipo = 'alerta.operacion' AND creado_en > now() - interval '24 hours'") -ne '0') { throw 'Hay una alerta de las últimas 24 horas y no se repetiría: esta prueba no puede comprobarla.' }
  Test-Descartes
  if ($script:fallas) { throw 'Hay mensajes descartados que no son de esta prueba. Revísalos antes, porque al terminar se vacía la cola.' }
  $env:SGAC_VIGILANCIA = '2s'
  Invoke-Compose up -d --no-deps --wait concurso
  $maria = Get-Token 'maria.rios@uteq.edu.ec'
  $laura = Get-Token 'laura.paredes@uteq.edu.ec'
  $marco = Get-Token 'marco.cedeno@uteq.edu.ec'
  $coordinador = Get-Token 'jorge.salazar@uteq.edu.ec'
  $script:token = $coordinador
  $convocatoria = New-Convocatoria 3
  $detalle = (Invoke-Api GET "/api/v1/convocatorias/$($convocatoria.id)").Cuerpo
  $oferta = @($detalle.ofertas | Where-Object { $_.docente -match 'Laura Paredes' })[0].id
  $tipos = @($detalle.version.documentos | Where-Object { $_.obligatorio } | ForEach-Object { $_.id })
  [IO.File]::WriteAllText("$temporal\bueno.pdf", '%PDF-1.4 documento de prueba')
  $script:token = $maria
  $carrera = (Invoke-Api GET "/api/v1/postulaciones/condiciones?idConvocatoria=$($convocatoria.id)").Cuerpo.carreras[0].id
  $r = Invoke-Api POST '/api/v1/postulaciones' $null (Get-Envio 'a' $oferta $carrera $tipos)
  $id = $r.Cuerpo.id
  Assert-Que 'La estudiante postula' ($r.Estado -eq 201) "$($r.Estado) $($r.Cuerpo.detail)"
  $habia = (Get-Avisos $maria).Count

  Write-Host 'Avisos detenido: la revisión continúa'
  Invoke-Compose stop avisos
  $script:token = $coordinador
  $documentos = @((Invoke-Api GET "$revision/$id").Cuerpo.documentos)
  $r = Invoke-Api PUT "$revision/$id/documentos" @(@{ id = $documentos[0].id; estado = 'OBSERVADO'; observacion = 'No se lee la firma.' })
  Assert-Que "El coordinador observa un documento ($($r.Segundos) s)" ($r.Estado -eq 200 -and $r.Segundos -lt 3) "$($r.Estado) $($r.Cuerpo.detail)"
  $script:token = $maria
  $r = Invoke-Api GET '/api/v1/avisos'
  Assert-Que "La bandeja informa que no está disponible ($($r.Segundos) s)" ($r.Estado -eq 503 -and $r.Segundos -lt 5) $r.Estado
  Assert-Que 'Tras tres fallos se genera la alerta' (Wait-Hasta { (Get-Alertas).Count -gt 0 } 40)
  Invoke-Compose start avisos
  Assert-Que 'Al volver, la estudiante recibe su aviso' (Wait-Hasta { (Get-Avisos $maria).Count -eq $habia + 1 } 60)
  $aviso = (Get-Avisos $maria)[0]
  Assert-Que 'El aviso lleva a su postulación' ($aviso.enlace -eq "/estudiante/postulaciones/$id" -and -not $aviso.leido) $aviso.enlace
  Assert-Que 'El administrador recibe una sola alerta, aunque vigilan dos instancias' (Wait-Hasta { @((Get-Avisos $marco) | Where-Object { $_.titulo -eq 'El servicio Avisos no responde' }).Count -eq 1 } 20) (Get-Alertas)
  $script:token = $maria
  $null = Invoke-Api PUT "/api/v1/avisos/$($aviso.id)/lectura"
  Assert-Que 'Queda leído' (Get-Avisos $maria)[0].leido

  Write-Host 'Admisión'
  $script:token = $maria
  $r = Invoke-Api POST "/api/v1/postulaciones/$id/documentos/$($documentos[0].id)/reemplazo" $null @('-F', "archivo=@$temporal\bueno.pdf;type=application/pdf")
  Assert-Que 'La estudiante reemplaza el documento' ($r.Estado -eq 200) "$($r.Estado) $($r.Cuerpo.detail)"
  $script:token = $coordinador
  $p = (Invoke-Api GET "$revision/$id").Cuerpo
  $null = Invoke-Api PUT "$revision/$id/documentos" @($p.documentos | Where-Object { $_.estado -eq 'PENDIENTE' } | ForEach-Object { @{ id = $_.id; estado = 'APROBADO'; observacion = $null } })
  $r = Invoke-Api POST "$revision/$id/admision" @{ admitida = $true }
  Assert-Que 'Sin aval ni requisitos no se admite' ($r.Estado -eq 409 -and $r.Cuerpo.detail -match 'aval favorable') "$($r.Estado) $($r.Cuerpo.detail)"
  $script:token = $laura
  $r = Invoke-Api PUT "$revision/$id/aval" @{ favorable = $true; observacion = $null }
  Assert-Que 'La docente registra su aval' ($r.Estado -eq 200) "$($r.Estado) $($r.Cuerpo.detail)"
  $script:token = $coordinador
  $r = Invoke-Api PUT "$revision/$id/requisitos" @($p.requisitos | Where-Object { $_.aplica } | ForEach-Object { @{ id = $_.id; resultado = 'CUMPLE' } })
  Assert-Que 'Se verifican los requisitos' ($r.Estado -eq 200 -and $r.Cuerpo.faltaParaAdmitir.Count -eq 0) "$($r.Estado) $($r.Cuerpo.detail) $($r.Cuerpo.faltaParaAdmitir)"
  [IO.File]::WriteAllText("$temporal\admision.json", '{"admitida":true}')
  $comunes = @('-k', '-s', '-m', '20', '-H', "Authorization: Bearer $coordinador", '-H', 'Content-Type: application/json', '--data-binary', "@$temporal\admision.json", '-w', '%{http_code}\n')
  $estados = @(& curl.exe -Z --parallel-immediate @comunes -o "$temporal\1.json" "$base$revision/$id/admision" --next @comunes -o "$temporal\2.json" "$base$revision/$id/admision") | Sort-Object
  Assert-Que 'Dos admisiones a la vez: una se registra y la otra se rechaza' (($estados -join ' ') -eq '200 409') ($estados -join ' ')
  Assert-Que 'La estudiante recibe un solo aviso' ((Wait-Hasta { (Get-Avisos $maria).Count -ge $habia + 2 }) -and (Get-Avisos $maria).Count -eq $habia + 2) (Get-Avisos $maria).Count

  Write-Host 'Cambios en la convocatoria publicada'
  $script:token = $coordinador
  $hasta = ([datetime]$detalle.inscripcionHasta).AddDays(2).ToString('yyyy-MM-dd')
  $r = Invoke-Api POST "/api/v1/convocatorias/$($convocatoria.id)/prorroga" @{ inscripcionHasta = $hasta; motivo = 'Prueba de prórroga' }
  Assert-Que 'Se prorroga la inscripción' ($r.Estado -eq 200 -and $r.Cuerpo.inscripcionHasta -eq $hasta) "$($r.Estado) $($r.Cuerpo.detail)"
  $r = Invoke-Api POST "/api/v1/convocatorias/$($convocatoria.id)/retiro" @{ idOferta = $oferta; motivo = 'Prueba de retiro' }
  Assert-Que 'Se retira la asignatura' ($r.Estado -eq 200) "$($r.Estado) $($r.Cuerpo.detail)"
  $script:token = $maria
  $r = Invoke-Api GET "/api/v1/postulaciones/$id"
  Assert-Que 'La postulación queda anulada con su motivo' ($r.Cuerpo.estado -eq 'ANULADA' -and $r.Cuerpo.motivoEstado -eq 'Prueba de retiro') $r.Cuerpo.estado
  Assert-Que 'Llega un aviso por cada cambio' ((Wait-Hasta { (Get-Avisos $maria).Count -ge $habia + 4 }) -and (Get-Avisos $maria).Count -eq $habia + 4) (Get-Avisos $maria).Count

  Write-Host 'Un mensaje que no se puede procesar'
  $null = docker compose exec -T rabbitmq sh -c 'rabbitmqadmin --non-interactive -u "$RABBITMQ_DEFAULT_USER" -p "$RABBITMQ_DEFAULT_PASS" publish message -e sgac.eventos -k documento.observado -m invalido'
  $titulo = 'Hay avisos sin entregar'
  Assert-Que 'Pasa a la cola de descartes y se alerta' (Wait-Hasta { @((Get-Avisos $marco) | Where-Object { $_.titulo -eq $titulo }).Count -eq 1 } 60) (Get-Alertas)
  $script:token = $coordinador
  $null = Invoke-Api POST "/api/v1/convocatorias/$($convocatoria.id)/anulacion" @{ motivo = 'Prueba de anulación' }
  Assert-Que 'Los mensajes siguientes se procesan' (Wait-Hasta { (Get-Dato avisos "SELECT count(*) FROM soporte.evento_recibido WHERE recibido_en > now() - interval '20 seconds'") -ne '0' } 20)
  Assert-Que 'Cada problema se alerta una sola vez' ((Get-Alertas).Count -eq 2) (Get-Alertas)
} finally {
  Invoke-Compose start avisos
  if ($env:SGAC_VIGILANCIA) { $null = docker compose exec -T rabbitmq rabbitmqctl purge_queue sgac.avisos.descartes }
  Remove-Convocatorias
  $uids = Get-Dato concurso "SELECT string_agg(quote_literal(uid), ',') FROM soporte.evento WHERE tipo = 'alerta.operacion' AND id_evento > $inicio"
  if ($uids) {
    $null = Get-Dato avisos "DELETE FROM soporte.aviso WHERE id_evento IN ($uids)"
    $null = Get-Dato concurso "DELETE FROM soporte.evento WHERE uid IN ($uids)"
  }
  Remove-Item Env:SGAC_VIGILANCIA -ErrorAction SilentlyContinue
  Invoke-Compose up -d --no-deps --wait concurso
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
