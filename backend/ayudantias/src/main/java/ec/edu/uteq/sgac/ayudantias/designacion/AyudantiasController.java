package ec.edu.uteq.sgac.ayudantias.designacion;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ayudantias")
@Tag(name = "Ayudantías")
@PreAuthorize("hasRole('COORDINADOR')")
class AyudantiasController {
  private final Designaciones designaciones;
  private final ConsultaAyudantias consulta;

  AyudantiasController(Designaciones designaciones, ConsultaAyudantias consulta) {
    this.designaciones = designaciones;
    this.consulta = consulta;
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('COORDINADOR', 'DECANO', 'DOCENTE', 'ESTUDIANTE')")
  Pagina<ConsultaAyudantias.Resumen> listar(@RequestParam(required = false) Integer idPeriodo, @RequestParam(required = false) ConsultaAyudantias.Estado estado,
      @RequestParam(required = false) String buscar, @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamano) {
    return consulta.listar(idPeriodo, estado, buscar, pagina, tamano);
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAnyRole('COORDINADOR', 'DECANO', 'DOCENTE', 'ESTUDIANTE')")
  ConsultaAyudantias.Detalle obtener(@PathVariable int id) {
    return consulta.obtener(id);
  }

  @GetMapping("/por-designar")
  Pagina<ConsultaAyudantias.PorDesignar> porDesignar(@RequestParam(required = false) String buscar, @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamano) {
    return consulta.porDesignar(buscar, pagina, tamano);
  }

  @GetMapping("/por-designar/{idPostulacion}")
  ConsultaAyudantias.Propuesta propuesta(@PathVariable int idPostulacion) {
    return consulta.propuesta(idPostulacion);
  }

  @GetMapping("/{id}/reemplazos")
  ConsultaAyudantias.Reemplazos reemplazos(@PathVariable int id) {
    return consulta.reemplazos(id);
  }

  @GetMapping("/{id}/reemplazos/{idPostulacion}")
  ConsultaAyudantias.Propuesta propuestaDeReemplazo(@PathVariable int id, @PathVariable int idPostulacion) {
    return consulta.propuestaDeReemplazo(id, idPostulacion);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  ConsultaAyudantias.Detalle designar(@RequestBody Designaciones.Designacion designacion) {
    return consulta.obtener(designaciones.designar(designacion));
  }

  @PostMapping("/{id}/docentes")
  ConsultaAyudantias.Detalle cambiarDocente(@PathVariable int id, @RequestBody Designaciones.CambioDeDocente cambio) {
    designaciones.cambiarDocente(id, cambio);
    return consulta.obtener(id);
  }
}
