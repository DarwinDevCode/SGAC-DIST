package ec.edu.uteq.sgac.concurso.resultados;

import ec.edu.uteq.sgac.concurso.convocatorias.ConsultaConvocatorias;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/convocatorias/{id}/resultados")
@Tag(name = "Convocatorias")
@PreAuthorize("hasRole('COORDINADOR')")
class ResultadosController {
  private final Publicacion publicacion;
  private final ConsultaConvocatorias consulta;

  ResultadosController(Publicacion publicacion, ConsultaConvocatorias consulta) {
    this.publicacion = publicacion;
    this.consulta = consulta;
  }

  @PostMapping
  ConsultaConvocatorias.Detalle publicar(@PathVariable int id, @RequestBody Publicacion.Pedido pedido) {
    publicacion.publicar(id, pedido);
    return consulta.obtener(id);
  }
}
