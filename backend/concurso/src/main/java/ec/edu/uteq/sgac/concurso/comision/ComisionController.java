package ec.edu.uteq.sgac.concurso.comision;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/convocatorias/{id}/comision")
@Tag(name = "Comisión de selección")
@PreAuthorize("hasRole('COORDINADOR')")
class ComisionController {
  private final Comisiones comisiones;

  ComisionController(Comisiones comisiones) {
    this.comisiones = comisiones;
  }

  @GetMapping
  Comisiones.Comision comision(@PathVariable int id) {
    return comisiones.obtener(id);
  }

  @PutMapping
  Comisiones.Comision registrarComision(@PathVariable int id, @RequestBody Comisiones.Registro d) {
    comisiones.registrar(id, d);
    return comisiones.obtener(id);
  }

  @PostMapping("/reemplazos")
  Comisiones.Comision reemplazarIntegrante(@PathVariable int id, @RequestBody Comisiones.Reemplazo d) {
    comisiones.reemplazar(id, d);
    return comisiones.obtener(id);
  }
}
