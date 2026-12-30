package ec.edu.uteq.sgac.ayudantias.reportes;

import ec.edu.uteq.sgac.comun.archivos.Descarga;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ayudantias")
@Tag(name = "Reportes")
class ReportesController {
  private final ReporteDeHoras horas;
  private final Historial historial;

  ReportesController(ReporteDeHoras horas, Historial historial) {
    this.horas = horas;
    this.historial = historial;
  }

  @GetMapping("/{id}/reporte-de-horas")
  @PreAuthorize("hasAnyRole('ESTUDIANTE', 'DOCENTE', 'COORDINADOR', 'DECANO')")
  @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary")))
  ResponseEntity<Resource> reporteDeHoras(@PathVariable int id, @RequestParam LocalDate desde, @RequestParam LocalDate hasta) {
    return Descarga.de(horas.generar(id, desde, hasta));
  }

  @GetMapping("/historial/{idEstudiante}")
  @PreAuthorize("hasAnyRole('COORDINADOR', 'DECANO')")
  List<Historial.Hecho> historial(@PathVariable int idEstudiante) {
    return historial.de(idEstudiante);
  }
}
