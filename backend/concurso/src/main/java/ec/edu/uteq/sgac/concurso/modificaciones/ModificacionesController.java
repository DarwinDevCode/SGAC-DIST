package ec.edu.uteq.sgac.concurso.modificaciones;

import ec.edu.uteq.sgac.concurso.convocatorias.ConsultaConvocatorias;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/convocatorias/{id}")
@Tag(name = "Convocatorias")
@PreAuthorize("hasRole('COORDINADOR')")
class ModificacionesController {
  private final Modificaciones modificaciones;
  private final ConsultaConvocatorias consulta;

  ModificacionesController(Modificaciones modificaciones, ConsultaConvocatorias consulta) {
    this.modificaciones = modificaciones;
    this.consulta = consulta;
  }

  @PostMapping("/prorroga")
  ConsultaConvocatorias.Detalle prorrogar(@PathVariable int id, @RequestBody Modificaciones.Prorroga d) {
    modificaciones.prorrogar(id, d);
    return consulta.obtener(id);
  }

  @PostMapping("/correccion")
  ConsultaConvocatorias.Detalle corregir(@PathVariable int id, @RequestBody Modificaciones.Correccion d) {
    modificaciones.corregir(id, d);
    return consulta.obtener(id);
  }

  @PostMapping("/retiro")
  ConsultaConvocatorias.Detalle retirar(@PathVariable int id, @RequestBody Modificaciones.Retiro d) {
    modificaciones.retirar(id, d);
    return consulta.obtener(id);
  }

  @PostMapping("/anulacion")
  ConsultaConvocatorias.Detalle anular(@PathVariable int id, @RequestBody Modificaciones.Anulacion d) {
    modificaciones.anular(id, d);
    return consulta.obtener(id);
  }
}
