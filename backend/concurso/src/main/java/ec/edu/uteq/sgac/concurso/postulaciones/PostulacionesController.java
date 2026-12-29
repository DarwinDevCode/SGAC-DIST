package ec.edu.uteq.sgac.concurso.postulaciones;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.concurso.archivos.Descarga;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/postulaciones")
@Tag(name = "Postulaciones")
@PreAuthorize("hasRole('ESTUDIANTE')")
class PostulacionesController {
  @Schema(name = "Desistimiento")
  record Desistimiento(@Schema(nullable = true) String motivo) {}

  private final Postulaciones postulaciones;
  private final ConsultaPostulaciones consulta;
  private final Inscripcion inscripcion;

  PostulacionesController(Postulaciones postulaciones, ConsultaPostulaciones consulta, Inscripcion inscripcion) {
    this.postulaciones = postulaciones;
    this.consulta = consulta;
    this.inscripcion = inscripcion;
  }

  /** Si el estudiante puede postular en una convocatoria y, si no, por qué. */
  @GetMapping("/condiciones")
  Inscripcion.Condiciones condiciones(@RequestParam int idConvocatoria) {
    return inscripcion.condiciones(idConvocatoria, UsuarioActual.obligatorio().id());
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  ConsultaPostulaciones.Detalle enviar(@RequestPart DatosPostulacion datos, @RequestPart(required = false) List<MultipartFile> archivos) {
    return consulta.obtener(postulaciones.enviar(datos, archivos == null ? List.of() : archivos));
  }

  @PostMapping("/{id}/desistimiento")
  ConsultaPostulaciones.Detalle desistir(@PathVariable int id, @RequestBody Desistimiento d) {
    postulaciones.desistir(id, d.motivo());
    return consulta.obtener(id);
  }

  @GetMapping
  Pagina<ConsultaPostulaciones.Resumen> listar(@RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamano) {
    return consulta.listar(pagina, tamano);
  }

  @GetMapping("/{id}")
  ConsultaPostulaciones.Detalle obtener(@PathVariable int id) {
    return consulta.obtener(id);
  }

  @PostMapping(value = "/{id}/documentos/{idDocumento}/reemplazo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  ConsultaPostulaciones.Detalle reemplazar(@PathVariable int id, @PathVariable int idDocumento, @RequestPart MultipartFile archivo) {
    postulaciones.reemplazar(id, idDocumento, archivo);
    return consulta.obtener(id);
  }

  @GetMapping("/{id}/documentos/{idDocumento}")
  @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/octet-stream", schema = @Schema(type = "string", format = "binary")))
  ResponseEntity<Resource> documento(@PathVariable int id, @PathVariable int idDocumento) {
    return Descarga.de(consulta.documento(id, idDocumento));
  }
}
