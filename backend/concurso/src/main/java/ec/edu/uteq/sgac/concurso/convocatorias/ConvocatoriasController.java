package ec.edu.uteq.sgac.concurso.convocatorias;

import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.concurso.normativa.DiasLaborables;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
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

@RestController
@RequestMapping("/api/v1/convocatorias")
@Tag(name = "Convocatorias")
@PreAuthorize("hasRole('COORDINADOR')")
class ConvocatoriasController {
  private final Convocatorias convocatorias;
  private final ConsultaConvocatorias consulta;
  private final OpcionesConvocatoria opciones;

  ConvocatoriasController(Convocatorias convocatorias, ConsultaConvocatorias consulta, OpcionesConvocatoria opciones) {
    this.convocatorias = convocatorias;
    this.consulta = consulta;
    this.opciones = opciones;
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('COORDINADOR', 'ESTUDIANTE')")
  List<ConsultaConvocatorias.Resumen> listar() {
    return consulta.listar();
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAnyRole('COORDINADOR', 'ESTUDIANTE')")
  ConsultaConvocatorias.Detalle obtener(@PathVariable int id) {
    return consulta.obtener(id);
  }

  @GetMapping("/opciones")
  OpcionesConvocatoria.Opciones opciones() {
    return opciones.para(UsuarioActual.obligatorio().idCarrera());
  }

  /** Fin de la inscripción según el plazo del reglamento. Es una propuesta: el coordinador puede cambiarla. */
  @GetMapping("/cierre-propuesto")
  DiasLaborables.Cierre cierrePropuesto(@RequestParam LocalDate desde) {
    return opciones.cierre(desde);
  }

  /** Informa todo lo que falta para publicar, sin guardar nada. */
  @PostMapping("/comprobacion")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void comprobar(@RequestBody EdicionConvocatoria d, @RequestParam boolean conBases) {
    convocatorias.comprobar(d, conBases);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  ConsultaConvocatorias.Detalle crear(@RequestBody EdicionConvocatoria d) {
    return consulta.obtener(convocatorias.crear(d));
  }

  @PutMapping("/{id}")
  ConsultaConvocatorias.Detalle guardar(@PathVariable int id, @RequestBody EdicionConvocatoria d) {
    convocatorias.guardar(id, d);
    return consulta.obtener(id);
  }

  @PostMapping("/{id}/publicacion")
  ConsultaConvocatorias.Detalle publicar(@PathVariable int id, @RequestBody EdicionConvocatoria d) {
    convocatorias.publicar(id, d);
    return consulta.obtener(id);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void descartar(@PathVariable int id) {
    convocatorias.descartar(id);
  }

  @PutMapping(value = "/{id}/bases", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  ConsultaConvocatorias.Detalle cambiarBases(@PathVariable int id, @RequestPart MultipartFile archivo) throws IOException {
    convocatorias.cambiarBases(id, archivo.getOriginalFilename(), archivo.getBytes());
    return consulta.obtener(id);
  }

  @GetMapping("/{id}/bases")
  @PreAuthorize("hasAnyRole('COORDINADOR', 'ESTUDIANTE')")
  @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary")))
  ResponseEntity<Resource> bases(@PathVariable int id) {
    var c = consulta.bases(id);
    return ResponseEntity.ok().contentType(MediaType.parseMediaType(c.tipoMime())).contentLength(c.tamano())
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(c.nombre(), StandardCharsets.UTF_8).build().toString())
        .body(new InputStreamResource(c.datos()));
  }
}
