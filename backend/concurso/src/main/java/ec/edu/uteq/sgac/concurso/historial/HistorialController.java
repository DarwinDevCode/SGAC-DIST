package ec.edu.uteq.sgac.concurso.historial;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/historial")
@Tag(name = "Historial")
@PreAuthorize("hasAnyRole('COORDINADOR', 'DECANO')")
class HistorialController {
  private final Historial historial;

  HistorialController(Historial historial) {
    this.historial = historial;
  }

  @GetMapping
  Pagina<Historial.Estudiante> estudiantes(@RequestParam(defaultValue = "") String texto, @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamano) {
    return historial.buscar(texto, pagina, tamano);
  }

  @GetMapping("/{idEstudiante}")
  Historial.DeEstudiante historialDe(@PathVariable int idEstudiante) {
    return historial.de(idEstudiante);
  }
}
