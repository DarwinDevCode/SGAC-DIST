package ec.edu.uteq.sgac.concurso.convocatorias;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Lo que Acceso consulta antes de cambiar la carrera de una asignatura. El gateway no publica esta ruta. */
@Hidden
@RestController
class OfertasInternas {

  record Respuesta(boolean tieneOfertas) {}

  private final CambioDeCarrera cambio;

  OfertasInternas(CambioDeCarrera cambio) {
    this.cambio = cambio;
  }

  @GetMapping("/interno/asignaturas/{id}/ofertas")
  @PreAuthorize("hasRole('ADMINISTRADOR')")
  Respuesta ofertas(@PathVariable int id) {
    return new Respuesta(cambio.tieneOfertas(id));
  }
}
