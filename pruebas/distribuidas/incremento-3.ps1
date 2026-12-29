# Comprueba las postulaciones con dos instancias de Concurso: envíos simultáneos, archivos, permisos y caída de una instancia.
# Usa datos ficticios. Termina a la fuerza una instancia de Concurso, la reanuda y al final borra lo que creó. Tarda cerca de un minuto.
. "$PSScriptRoot\comun.ps1"
$ruta = '/api/v1/postulaciones'

# Parámetros de curl para enviar una postulación con todos los documentos obligatorios
function Get-Envio([string]$Nombre, [int]$Oferta, [string]$Archivo) {
  $datos = @{ idOferta = $Oferta; idCarrera = $carrera; semestre = 6; porcentajeMalla = 62.5; calificacion = 9.1; horasDisponibles = 10; practicaLaboral = $false; documentos = @($tipos) }
  [IO.File]::WriteAllText("$temporal\$Nombre.json", ($datos | ConvertTo-Json -Depth 4), (New-Object Text.UTF8Encoding($false)))
  @('-F', "datos=@$temporal\$Nombre.json;type=application/json") + @($tipos | ForEach-Object { '-F'; "archivos=@$Archivo;type=application/pdf" })
}
function Get-Activas { [int](Get-Dato concurso "SELECT count(*) FROM seleccion.postulacion JOIN seleccion.oferta USING (id_oferta) WHERE id_convocatoria = $($convocatoria.id) AND postulacion.estado NOT IN ('DESISTIDA', 'ANULADA')") }
function Get-Archivos {
  $enDisco = @(docker compose exec -T concurso sh -c 'ls /archivos/postulaciones 2>/dev/null').Count
  "$enDisco $(Get-Dato concurso "SELECT count(*) FROM soporte.archivo WHERE clave LIKE 'postulaciones/%'")"
}

try {
  Write-Host 'Preparación'
  $maria = Get-Token 'maria.rios@uteq.edu.ec'
  $carlos = Get-Token 'carlos.andrade@uteq.edu.ec'
  $coordinador = Get-Token 'jorge.salazar@uteq.edu.ec'
  $script:token = $coordinador
  $convocatoria = New-Convocatoria
  $script:token = $maria
  $detalle = (Invoke-Api GET "/api/v1/convocatorias/$($convocatoria.id)").Cuerpo
  $ofertas = @($detalle.ofertas.id)
  $tipos = @($detalle.version.documentos | Where-Object { $_.obligatorio } | ForEach-Object { $_.id })
  $carrera = (Invoke-Api GET "$ruta/condiciones?idConvocatoria=$($convocatoria.id)").Cuerpo.carreras[0].id
  [IO.File]::WriteAllText("$temporal\bueno.pdf", '%PDF-1.4 documento de prueba')
  [IO.File]::WriteAllText("$temporal\falso.pdf", 'MZ esto no es un PDF')
  $instancias = @(docker compose ps -q concurso)
  Assert-Que 'Hay dos instancias de Concurso' ($instancias.Count -eq 2) $instancias.Count

  Write-Host 'Archivos y permisos'
  $antes = Get-Archivos
  $r = Invoke-Api POST $ruta $null (Get-Envio 'a' $ofertas[0] "$temporal\falso.pdf")
  Assert-Que 'Se rechaza un archivo con extensión PDF y otro contenido' ($r.Estado -eq 400 -and (ConvertTo-Json $r.Cuerpo.errores) -match 'no es un ') $r.Estado
  Assert-Que 'No queda la postulación ni ningún archivo' ((Get-Activas) -eq 0 -and (Get-Archivos) -eq $antes) (Get-Archivos)
  $script:token = $coordinador
  Assert-Que 'Un coordinador no puede postular' ((Invoke-Api POST $ruta $null (Get-Envio 'a' $ofertas[0] "$temporal\bueno.pdf")).Estado -eq 403)
  $script:token = ''
  Assert-Que 'Sin sesión no se puede postular' ((Invoke-Api POST $ruta $null (Get-Envio 'a' $ofertas[0] "$temporal\bueno.pdf")).Estado -eq 401)

  Write-Host 'Dos envíos de la misma persona al mismo tiempo'
  $comunes = @('-k', '-s', '-m', '20', '-H', "Authorization: Bearer $maria", '-w', '%{http_code}\n')
  $uno = $comunes + (Get-Envio 'a' $ofertas[0] "$temporal\bueno.pdf") + @('-o', "$temporal\1.json", "$base$ruta")
  $dos = $comunes + (Get-Envio 'b' $ofertas[1] "$temporal\bueno.pdf") + @('-o', "$temporal\2.json", "$base$ruta")
  $estados = @(& curl.exe -Z --parallel-immediate @uno --next @dos) | Sort-Object
  Assert-Que 'Una se registra y la otra se rechaza' (($estados -join ' ') -eq '201 409') ($estados -join ' ')
  Assert-Que 'Queda una sola postulación' ((Get-Activas) -eq 1) (Get-Activas)
  $script:token = $maria
  $propia = (Invoke-Api GET $ruta).Cuerpo.contenido[0].id
  $documento = (Invoke-Api GET "$ruta/$propia").Cuerpo.documentos[0].id
  Assert-Que 'Quien la envió descarga su documento' ((Invoke-Api GET "$ruta/$propia/documentos/$documento").Cuerpo -match '^%PDF')
  $script:token = $carlos
  Assert-Que 'Otro estudiante no la ve ni descarga sus documentos' ((Invoke-Api GET "$ruta/$propia").Estado -eq 404 -and (Invoke-Api GET "$ruta/$propia/documentos/$documento").Estado -eq 404)

  Write-Host 'Una instancia termina a la fuerza mientras se consulta'
  $consultas = Start-Job { param($url, $token) & curl.exe -k -s -m 10 -H "Authorization: Bearer $token" -o NUL -w '%{http_code} %{time_total}\n' --rate 25/s "$url/api/v1/postulaciones?n=[1-200]" } -ArgumentList $base, $maria
  Start-Sleep 3
  $null = docker kill $instancias[0]
  $script:token = $carlos
  $r = Invoke-Api POST $ruta $null (Get-Envio 'a' $ofertas[0] "$temporal\bueno.pdf")
  Assert-Que "Se puede postular con la otra ($($r.Segundos) s)" ($r.Estado -eq 201) "$($r.Estado) $($r.Cuerpo.detail)"
  $resultados = @($consultas | Wait-Job -Timeout 60 | Receive-Job)
  $malas = @($resultados | Where-Object { $_ -notmatch '^200 ' })
  $peor = ($resultados | ForEach-Object { [double]::Parse($_.Split(' ')[1], [Globalization.CultureInfo]::InvariantCulture) } | Measure-Object -Maximum).Maximum
  Assert-Que "Ninguna de las $($resultados.Count) consultas falla; la más lenta tarda $peor s" ($resultados.Count -eq 200 -and $malas.Count -eq 0) ($malas -join '; ')
  $null = docker start $instancias[0]
  Assert-Que 'La instancia vuelve a estar sana' (Wait-Hasta { (docker inspect -f '{{.State.Health.Status}}' $instancias[0]) -eq 'healthy' } 60)
  Start-Sleep 11
  $trazas = 1..6 | ForEach-Object { $null = Invoke-Api GET $ruta; $script:traza }
  $atendieron = @($instancias | Where-Object { $salida = (docker logs --since 1m $_) -join ''; $trazas | Where-Object { $salida.Contains($_) } })
  Assert-Que 'Las dos atienden otra vez' ($atendieron.Count -eq 2) $atendieron.Count

  Write-Host 'Desistimiento y plazo'
  $script:token = $maria
  $r = Invoke-Api POST "$ruta/$propia/desistimiento" @{ motivo = 'Prueba' }
  Assert-Que 'El estudiante desiste' ($r.Estado -eq 200 -and $r.Cuerpo.estado -eq 'DESISTIDA') $r.Estado
  $null = Get-Dato concurso "SET session_replication_role = replica; UPDATE seleccion.convocatoria SET inscripcion_desde = inscripcion_desde - 30, inscripcion_hasta = soporte.fn_fecha_local() - 1 WHERE id_convocatoria = $($convocatoria.id)"
  $r = Invoke-Api POST $ruta $null (Get-Envio 'a' $ofertas[0] "$temporal\bueno.pdf")
  Assert-Que 'No se admite una postulación después del cierre' ($r.Estado -eq 409 -and $r.Cuerpo.detail -match 'terminó') "$($r.Estado) $($r.Cuerpo.detail)"
  Test-Descartes
} finally {
  if ($instancias) { $null = docker start @instancias }
  Get-Job | Remove-Job -Force
  Remove-Convocatorias
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
