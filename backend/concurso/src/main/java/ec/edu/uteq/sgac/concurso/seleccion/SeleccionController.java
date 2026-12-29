package ec.edu.uteq.sgac.concurso.seleccion;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.concurso.actas.Actas;
import ec.edu.uteq.sgac.concurso.archivos.Descarga;
import ec.edu.uteq.sgac.concurso.convocatorias.ConsultaConvocatorias.EstadoOferta;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Integrar una comisión no es un rol de la cuenta: además del rol, cada operación comprueba que la persona la integre hoy (RF-020). */
@RestController
@RequestMapping("/api/v1/seleccion")
@Tag(name = "Selección")
@PreAuthorize("hasAnyRole('DECANO', 'COORDINADOR', 'DOCENTE')")
class SeleccionController {
  private final ConsultaSeleccion consulta;
  private final Calificaciones calificaciones;
  private final Citaciones citaciones;
  private final Cierre cierre;
  private final Correcciones correcciones;
  private final Actas actas;

  SeleccionController(ConsultaSeleccion consulta, Calificaciones calificaciones, Citaciones citaciones, Cierre cierre, Correcciones correcciones, Actas actas) {
    this.consulta = consulta;
    this.calificaciones = calificaciones;
    this.citaciones = citaciones;
    this.cierre = cierre;
    this.correcciones = correcciones;
    this.actas = actas;
  }

  @GetMapping
  List<ConsultaSeleccion.Convocatoria> convocatoriasPorCalificar() {
    return consulta.convocatorias();
  }

  @GetMapping("/ofertas/{id}")
  ConsultaSeleccion.Oferta concurso(@PathVariable int id) {
    return consulta.oferta(id);
  }

  @GetMapping("/ofertas/{id}/postulaciones")
  Pagina<ConsultaSeleccion.Resumen> postulacionesPorCalificar(@PathVariable int id, @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamano) {
    return consulta.postulaciones(id, pagina, tamano);
  }

  @PutMapping("/ofertas/{id}/citaciones")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void citar(@PathVariable int id, @RequestBody List<Citaciones.CitacionDePostulante> citas) {
    citaciones.registrar(id, citas);
  }

  @GetMapping("/ofertas/{id}/cierre")
  Cierre.Vista ordenDeMerito(@PathVariable int id) {
    return cierre.consultar(id);
  }

  @PostMapping("/ofertas/{id}/cierre")
  Cierre.Vista cerrarCalificacion(@PathVariable int id, @RequestBody Cierre.Pedido pedido) {
    cierre.cerrar(id, pedido);
    return cierre.consultar(id);
  }

  @GetMapping("/ofertas/{id}/acta")
  @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary")))
  ResponseEntity<Resource> acta(@PathVariable int id) {
    if (consulta.oferta(id).estado() == EstadoOferta.ACTIVA) throw ReglaException.conflicto("El acta se genera al cerrar la calificación.");
    return Descarga.de(actas.leer(id));
  }

  @Schema(name = "ActasPedidas")
  record ActasPedidas(int cantidad) {}

  @PostMapping("/convocatorias/{id}/actas")
  @ResponseStatus(HttpStatus.ACCEPTED)
  ActasPedidas generarActas(@PathVariable int id) {
    consulta.integra(id);
    return new ActasPedidas(actas.pedirTodas(id));
  }

  @GetMapping("/postulaciones/{id}")
  ConsultaSeleccion.Evaluacion evaluacion(@PathVariable int id) {
    return consulta.evaluacion(id);
  }

  @GetMapping("/postulaciones/{id}/documentos/{idDocumento}")
  @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/octet-stream", schema = @Schema(type = "string", format = "binary")))
  ResponseEntity<Resource> documentoDelPostulante(@PathVariable int id, @PathVariable int idDocumento) {
    return Descarga.de(consulta.documento(id, idDocumento));
  }

  @PutMapping("/postulaciones/{id}/calificaciones/{idComponente}")
  ConsultaSeleccion.Evaluacion calificar(@PathVariable int id, @PathVariable int idComponente, @RequestBody List<Calificaciones.DatosDeRubro> rubros) {
    calificaciones.registrar(id, idComponente, rubros);
    return consulta.evaluacion(id);
  }

  /** Cómo quedaría el orden de mérito. No guarda nada. */
  @PostMapping("/postulaciones/{id}/correcciones/previa")
  Cierre.Vista previaDeCorreccion(@PathVariable int id, @RequestBody Correcciones.Pedido pedido) {
    return correcciones.previa(id, pedido);
  }

  @PostMapping("/postulaciones/{id}/correcciones")
  ConsultaSeleccion.Evaluacion corregirCalificacion(@PathVariable int id, @RequestBody Correcciones.Pedido pedido) {
    correcciones.corregir(id, pedido);
    return consulta.evaluacion(id);
  }

  @PostMapping("/postulaciones/{id}/inasistencia")
  ConsultaSeleccion.Evaluacion registrarInasistencia(@PathVariable int id) {
    calificaciones.inasistencia(id);
    return consulta.evaluacion(id);
  }
}
