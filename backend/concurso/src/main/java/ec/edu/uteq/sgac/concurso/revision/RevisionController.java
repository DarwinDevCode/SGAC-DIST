package ec.edu.uteq.sgac.concurso.revision;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.concurso.archivos.Descarga;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Estado;
import ec.edu.uteq.sgac.concurso.seleccion.Correcciones;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/revision/postulaciones")
@Tag(name = "Revisión de postulaciones")
@PreAuthorize("hasRole('COORDINADOR')")
class RevisionController {
  private final Revision revision;
  private final CorreccionDeAdmision correccion;
  private final ConsultaRevision consulta;

  RevisionController(Revision revision, CorreccionDeAdmision correccion, ConsultaRevision consulta) {
    this.revision = revision;
    this.correccion = correccion;
    this.consulta = consulta;
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('COORDINADOR', 'DOCENTE')")
  Pagina<ConsultaRevision.Resumen> listar(@RequestParam(required = false) Integer idConvocatoria, @RequestParam(required = false) Integer idOferta,
      @RequestParam(required = false) Estado estado, @RequestParam(required = false) ConsultaRevision.Tarea tarea, @RequestParam(required = false) String buscar,
      @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamano) {
    return consulta.listar(idConvocatoria, idOferta, estado, tarea, buscar, pagina, tamano);
  }

  @GetMapping("/convocatorias")
  @PreAuthorize("hasAnyRole('COORDINADOR', 'DOCENTE')")
  List<ConsultaRevision.Convocatoria> convocatorias() {
    return consulta.convocatorias();
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAnyRole('COORDINADOR', 'DOCENTE')")
  ConsultaRevision.Detalle obtener(@PathVariable int id) {
    return consulta.obtener(id);
  }

  @GetMapping("/{id}/documentos/{idDocumento}")
  @PreAuthorize("hasAnyRole('COORDINADOR', 'DOCENTE')")
  @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/octet-stream", schema = @Schema(type = "string", format = "binary")))
  ResponseEntity<Resource> documento(@PathVariable int id, @PathVariable int idDocumento) {
    return Descarga.de(consulta.documento(id, idDocumento));
  }

  @PutMapping("/{id}/aval")
  @PreAuthorize("hasRole('DOCENTE')")
  ConsultaRevision.Detalle registrarAval(@PathVariable int id, @RequestBody Revision.DecisionDeAval decision) {
    revision.aval(id, decision);
    return consulta.obtener(id);
  }

  @PutMapping("/{id}/requisitos")
  ConsultaRevision.Detalle verificarRequisitos(@PathVariable int id, @RequestBody List<Revision.RequisitoVerificado> verificados) {
    revision.requisitos(id, verificados);
    return consulta.obtener(id);
  }

  @PostMapping("/{id}/admision")
  ConsultaRevision.Detalle decidirAdmision(@PathVariable int id, @RequestBody Revision.DecisionDeAdmision decision) {
    revision.decidir(id, decision);
    return consulta.obtener(id);
  }

  /** A quiénes les cambiaría el resultado. No guarda nada. */
  @PostMapping("/{id}/correcciones/previa")
  List<Correcciones.CambioDeResultado> previaDeCorreccion(@PathVariable int id, @RequestBody CorreccionDeAdmision.Pedido pedido) {
    return correccion.previa(id, pedido);
  }

  @PostMapping("/{id}/correcciones")
  ConsultaRevision.Detalle corregirAdmision(@PathVariable int id, @RequestBody CorreccionDeAdmision.Pedido pedido) {
    correccion.corregir(id, pedido);
    return consulta.obtener(id);
  }

  @PutMapping("/{id}/documentos")
  ConsultaRevision.Detalle revisarDocumentos(@PathVariable int id, @RequestBody List<Revision.DocumentoRevisado> revisados) {
    revision.documentos(id, revisados);
    return consulta.obtener(id);
  }
}
