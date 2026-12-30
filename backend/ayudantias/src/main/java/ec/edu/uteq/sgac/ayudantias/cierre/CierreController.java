package ec.edu.uteq.sgac.ayudantias.cierre;

import ec.edu.uteq.sgac.comun.archivos.Descarga;
import ec.edu.uteq.sgac.comun.datos.Pagina;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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

/** Desde el incumplimiento hasta el certificado. Cada paso lo registra una persona distinta. */
@RestController
@RequestMapping("/api/v1/ayudantias")
@Tag(name = "Cierre")
@PreAuthorize("hasAnyRole('ESTUDIANTE', 'DOCENTE', 'COORDINADOR', 'DECANO')")
class CierreController {
  private final ConsultaCierre consulta;
  private final Incumplimientos incumplimientos;
  private final Terminaciones terminaciones;
  private final InformesFinales informes;
  private final Autorizaciones autorizaciones;
  private final Certificados certificados;

  CierreController(ConsultaCierre consulta, Incumplimientos incumplimientos, Terminaciones terminaciones, InformesFinales informes, Autorizaciones autorizaciones, Certificados certificados) {
    this.consulta = consulta;
    this.incumplimientos = incumplimientos;
    this.terminaciones = terminaciones;
    this.informes = informes;
    this.autorizaciones = autorizaciones;
    this.certificados = certificados;
  }

  @GetMapping("/{id}/cierre")
  ConsultaCierre.Cierre obtener(@PathVariable int id) {
    return consulta.obtener(id);
  }

  @PostMapping("/{id}/incumplimientos")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasRole('DOCENTE')")
  ConsultaCierre.Cierre incumplio(@PathVariable int id, @RequestBody Incumplimientos.Nuevo incumplimiento) {
    incumplimientos.registrar(id, incumplimiento);
    return consulta.obtener(id);
  }

  @PostMapping(value = "/{id}/terminacion", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasRole('COORDINADOR')")
  ConsultaCierre.Cierre terminar(@PathVariable int id, @RequestPart Terminaciones.Nueva datos, @RequestPart(required = false) MultipartFile archivo) {
    terminaciones.registrar(id, datos, archivo);
    return consulta.obtener(id);
  }

  @GetMapping("/{id}/terminacion/respaldo")
  @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/octet-stream", schema = @Schema(type = "string", format = "binary")))
  ResponseEntity<Resource> respaldo(@PathVariable int id) {
    return Descarga.de(terminaciones.respaldo(id));
  }

  @PutMapping("/{id}/informe-final")
  @PreAuthorize("hasRole('DOCENTE')")
  ConsultaCierre.Cierre informar(@PathVariable int id, @RequestBody InformesFinales.Nuevo informe) {
    informes.registrar(id, informe);
    return consulta.obtener(id);
  }

  @GetMapping("/certificados")
  @PreAuthorize("hasRole('DECANO')")
  Pagina<Autorizaciones.Resumen> certificados(@RequestParam(defaultValue = "POR_AUTORIZAR") Autorizaciones.Situacion situacion, @RequestParam(defaultValue = "0") int pagina,
      @RequestParam(defaultValue = "20") int tamano) {
    return autorizaciones.listar(situacion, pagina, tamano);
  }

  @PostMapping("/certificados")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasRole('DECANO')")
  void autorizar(@RequestBody Autorizaciones.Autorizacion autorizacion) {
    autorizaciones.autorizar(autorizacion);
  }

  /** Emite el certificado la primera vez; después devuelve el mismo. */
  @PostMapping("/{id}/certificado")
  @PreAuthorize("hasRole('ESTUDIANTE')")
  ConsultaCierre.Cierre emitir(@PathVariable int id) {
    certificados.emitir(id);
    return consulta.obtener(id);
  }

  @GetMapping("/{id}/certificado")
  @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/octet-stream", schema = @Schema(type = "string", format = "binary")))
  ResponseEntity<Resource> certificado(@PathVariable int id) {
    return Descarga.de(certificados.leer(id));
  }
}
