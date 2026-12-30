package ec.edu.uteq.sgac.ayudantias.seguimiento;

import ec.edu.uteq.sgac.comun.archivos.Descarga;
import ec.edu.uteq.sgac.comun.datos.Pagina;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Lo registra el ayudante y lo revisa su docente responsable. Qué ayudantías alcanza cada uno se decide en las consultas. */
@RestController
@RequestMapping("/api/v1/ayudantias")
@Tag(name = "Seguimiento")
@PreAuthorize("hasAnyRole('ESTUDIANTE', 'DOCENTE')")
class SeguimientoController {
  private final Planificacion planificacion;
  private final Actividades actividades;
  private final ConsultaActividades consulta;
  private final Informes informes;

  SeguimientoController(Planificacion planificacion, Actividades actividades, ConsultaActividades consulta, Informes informes) {
    this.planificacion = planificacion;
    this.actividades = actividades;
    this.consulta = consulta;
    this.informes = informes;
  }

  /** Sin un día, la semana actual o la más cercana de la ayudantía. */
  @GetMapping("/{id}/planificacion")
  Planificacion.Semana planificacion(@PathVariable int id, @RequestParam(required = false) LocalDate dia) {
    return planificacion.obtener(id, dia);
  }

  @PutMapping("/{id}/planificacion/{semana}")
  @PreAuthorize("hasRole('ESTUDIANTE')")
  Planificacion.Semana planificar(@PathVariable int id, @PathVariable LocalDate semana, @RequestBody List<Planificacion.NuevaSesion> sesiones) {
    return planificacion.guardar(id, semana, sesiones);
  }

  @GetMapping("/{id}/avance")
  ConsultaActividades.Avance avance(@PathVariable int id) {
    return consulta.avance(id);
  }

  @GetMapping("/actividades/opciones")
  Actividades.Opciones opciones() {
    return actividades.opciones();
  }

  @GetMapping("/actividades")
  Pagina<ConsultaActividades.Resumen> actividades(@RequestParam(required = false) Integer idAyudantia, @RequestParam(required = false) ConsultaActividades.Estado estado,
      @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamano) {
    return consulta.listar(idAyudantia, estado, pagina, tamano);
  }

  @GetMapping("/actividades/{id}")
  ConsultaActividades.Detalle actividad(@PathVariable int id) {
    return consulta.obtener(id);
  }

  @GetMapping("/actividades/{id}/evidencias/{idArchivo}")
  @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/octet-stream", schema = @Schema(type = "string", format = "binary")))
  ResponseEntity<Resource> evidencia(@PathVariable int id, @PathVariable int idArchivo) {
    return Descarga.de(consulta.evidencia(id, idArchivo));
  }

  @PostMapping(value = "/{id}/actividades", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasRole('ESTUDIANTE')")
  ConsultaActividades.Detalle registrar(@PathVariable int id, @RequestPart Actividades.DatosActividad datos, @RequestPart(required = false) List<MultipartFile> archivos) {
    return consulta.obtener(actividades.registrar(id, datos, archivos == null ? List.of() : archivos));
  }

  @PutMapping(value = "/actividades/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasRole('ESTUDIANTE')")
  ConsultaActividades.Detalle corregir(@PathVariable int id, @RequestPart Actividades.DatosActividad datos, @RequestPart(required = false) List<MultipartFile> archivos) {
    actividades.corregir(id, datos, archivos == null ? List.of() : archivos);
    return consulta.obtener(id);
  }

  @PostMapping("/actividades/revision")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasRole('DOCENTE')")
  void revisar(@RequestBody Actividades.Revision revision) {
    actividades.revisar(revision);
  }

  @GetMapping("/{id}/informes")
  Informes.Periodos periodos(@PathVariable int id) {
    return informes.periodos(id);
  }

  @PostMapping("/{id}/informes")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasRole('ESTUDIANTE')")
  Informes.Detalle enviar(@PathVariable int id, @RequestBody Informes.NuevoInforme informe) {
    return informes.obtener(informes.enviar(id, informe));
  }

  @GetMapping("/informes")
  Pagina<Informes.Resumen> informes(@RequestParam(required = false) Informes.Estado estado, @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamano) {
    return informes.listar(estado, pagina, tamano);
  }

  @GetMapping("/informes/{id}")
  Informes.Detalle informe(@PathVariable int id) {
    return informes.obtener(id);
  }

  @PutMapping("/informes/{id}")
  @PreAuthorize("hasRole('ESTUDIANTE')")
  Informes.Detalle corregirInforme(@PathVariable int id, @RequestBody Informes.Correccion correccion) {
    informes.corregir(id, correccion);
    return informes.obtener(id);
  }

  @PostMapping("/informes/{id}/revision")
  @PreAuthorize("hasRole('DOCENTE')")
  Informes.Detalle revisarInforme(@PathVariable int id, @RequestBody Informes.Revision revision) {
    informes.revisar(id, revision);
    return informes.obtener(id);
  }
}
