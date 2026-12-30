package ec.edu.uteq.sgac.concurso.normativa;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Lo que configura el gestor normativo (CU-10 a CU-12). */
@RestController
@RequestMapping("/api/v1/normativa")
@Tag(name = "Normativa")
@PreAuthorize("hasRole('GESTOR_NORMATIVO')")
class NormativaController {
  private final Reglamentos reglamentos;
  private final ConsultaReglamentos consulta;
  private final CalendarioNoLaborable calendario;

  NormativaController(Reglamentos reglamentos, ConsultaReglamentos consulta, CalendarioNoLaborable calendario) {
    this.reglamentos = reglamentos;
    this.consulta = consulta;
    this.calendario = calendario;
  }

  @GetMapping("/reglamentos")
  List<ConsultaReglamentos.Resumen> reglamentos() {
    return consulta.listar();
  }

  @GetMapping("/reglamentos/{id}")
  ConsultaReglamentos.Detalle reglamento(@PathVariable int id) {
    return consulta.obtener(id);
  }

  @PostMapping("/reglamentos")
  @ResponseStatus(HttpStatus.CREATED)
  ConsultaReglamentos.Detalle crearReglamento(@RequestBody Contenido contenido) {
    return consulta.obtener(reglamentos.crear(contenido));
  }

  @PostMapping("/reglamentos/{id}/copias")
  @ResponseStatus(HttpStatus.CREATED)
  ConsultaReglamentos.Detalle copiarReglamento(@PathVariable int id, @RequestBody Reglamentos.Copia copia) {
    return consulta.obtener(reglamentos.copiar(id, copia));
  }

  @PutMapping("/reglamentos/{id}")
  ConsultaReglamentos.Detalle guardarReglamento(@PathVariable int id, @RequestBody Reglamentos.Edicion edicion) {
    reglamentos.guardar(id, edicion);
    return consulta.obtener(id);
  }

  @DeleteMapping("/reglamentos/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void eliminarReglamento(@PathVariable int id) {
    reglamentos.eliminar(id);
  }

  @PostMapping("/reglamentos/{id}/activacion")
  ConsultaReglamentos.Detalle activarReglamento(@PathVariable int id, @RequestBody Reglamentos.Activacion activacion) {
    reglamentos.activar(id, activacion);
    return consulta.obtener(id);
  }

  @PostMapping("/reglamentos/{id}/derogacion")
  ConsultaReglamentos.Detalle derogarReglamento(@PathVariable int id, @RequestBody Reglamentos.Derogacion derogacion) {
    reglamentos.derogar(id, derogacion);
    return consulta.obtener(id);
  }

  @GetMapping("/dias-no-laborables")
  List<CalendarioNoLaborable.Dia> dias(@RequestParam int anio) {
    return calendario.listar(anio);
  }

  @PostMapping("/dias-no-laborables")
  @ResponseStatus(HttpStatus.CREATED)
  CalendarioNoLaborable.Dia registrarDia(@RequestBody CalendarioNoLaborable.Edicion dia) {
    return calendario.registrar(dia);
  }

  @PutMapping("/dias-no-laborables/{id}")
  CalendarioNoLaborable.Dia corregirDia(@PathVariable int id, @RequestBody CalendarioNoLaborable.Edicion dia) {
    return calendario.corregir(id, dia);
  }

  @DeleteMapping("/dias-no-laborables/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void eliminarDia(@PathVariable int id) {
    calendario.eliminar(id);
  }
}
