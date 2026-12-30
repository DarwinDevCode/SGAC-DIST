package ec.edu.uteq.sgac.concurso.actas;

import ec.edu.uteq.sgac.comun.archivos.Descarga;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/convocatorias")
@Tag(name = "Reportes")
class ReporteController {
  private final ReporteDeResultados resultados;

  ReporteController(ReporteDeResultados resultados) {
    this.resultados = resultados;
  }

  @GetMapping("/{id}/resultados/reporte")
  @PreAuthorize("hasAnyRole('COORDINADOR', 'DECANO')")
  @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary")))
  ResponseEntity<Resource> reporteDeResultados(@PathVariable int id) {
    return Descarga.de(resultados.generar(id));
  }
}
