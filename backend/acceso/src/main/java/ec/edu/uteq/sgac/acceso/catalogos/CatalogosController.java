package ec.edu.uteq.sgac.acceso.catalogos;

import ec.edu.uteq.sgac.acceso.catalogos.EventosCatalogo.Catalogo;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Catálogos académicos")
@PreAuthorize("hasRole('ADMINISTRADOR')")
class CatalogosController {

  @Schema(name = "CambioEstadoCatalogo")
  record CambioEstado(@NotNull(message = "Indica el estado.") Boolean activo) {}

  private final Periodos periodos;
  private final Estructura estructura;
  private final Responsables responsables;

  CatalogosController(Periodos periodos, Estructura estructura, Responsables responsables) {
    this.periodos = periodos;
    this.estructura = estructura;
    this.responsables = responsables;
  }

  /** El período vigente se muestra a todas las personas, cualquiera que sea su rol. */
  @GetMapping("/periodos")
  @PreAuthorize("isAuthenticated()")
  List<Periodos.Periodo> periodos() {
    return periodos.listar();
  }

  @PostMapping("/periodos")
  @ResponseStatus(HttpStatus.CREATED)
  Periodos.Periodo registrarPeriodo(@RequestBody Periodos.EdicionPeriodo d) {
    return periodos.registrar(d);
  }

  @PutMapping("/periodos/{id}")
  Periodos.Periodo actualizarPeriodo(@PathVariable int id, @RequestBody Periodos.EdicionPeriodo d) {
    return periodos.actualizar(id, d);
  }

  @PutMapping("/periodos/{id}/vigente")
  Periodos.Periodo marcarVigente(@PathVariable int id) {
    return periodos.marcarVigente(id);
  }

  @GetMapping("/unidades")
  List<Estructura.Unidad> unidades() {
    return estructura.unidades();
  }

  @PostMapping("/unidades")
  @ResponseStatus(HttpStatus.CREATED)
  Estructura.Unidad registrarUnidad(@RequestBody Estructura.EdicionUnidad d) {
    return estructura.registrar(d);
  }

  @PutMapping("/unidades/{id}")
  Estructura.Unidad actualizarUnidad(@PathVariable int id, @RequestBody Estructura.EdicionUnidad d) {
    return estructura.actualizar(id, d);
  }

  @PutMapping("/unidades/{id}/estado")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void estadoUnidad(@PathVariable int id, @Valid @RequestBody CambioEstado c) {
    estructura.cambiarEstado(Catalogo.UNIDAD, id, c.activo());
  }

  @GetMapping("/carreras")
  List<Estructura.Carrera> carreras() {
    return estructura.carreras();
  }

  @PostMapping("/carreras")
  @ResponseStatus(HttpStatus.CREATED)
  Estructura.Carrera registrarCarrera(@RequestBody Estructura.EdicionCarrera d) {
    return estructura.registrar(d);
  }

  @PutMapping("/carreras/{id}")
  Estructura.Carrera actualizarCarrera(@PathVariable int id, @RequestBody Estructura.EdicionCarrera d) {
    return estructura.actualizar(id, d);
  }

  @PutMapping("/carreras/{id}/estado")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void estadoCarrera(@PathVariable int id, @Valid @RequestBody CambioEstado c) {
    estructura.cambiarEstado(Catalogo.CARRERA, id, c.activo());
  }

  @GetMapping("/asignaturas")
  List<Estructura.Asignatura> asignaturas() {
    return estructura.asignaturas();
  }

  @PostMapping("/asignaturas")
  @ResponseStatus(HttpStatus.CREATED)
  Estructura.Asignatura registrarAsignatura(@RequestBody Estructura.EdicionAsignatura d) {
    return estructura.registrar(d);
  }

  @PutMapping("/asignaturas/{id}")
  Estructura.Asignatura actualizarAsignatura(@PathVariable int id, @RequestBody Estructura.EdicionAsignatura d) {
    return estructura.actualizar(id, d);
  }

  @PutMapping("/asignaturas/{id}/estado")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void estadoAsignatura(@PathVariable int id, @Valid @RequestBody CambioEstado c) {
    estructura.cambiarEstado(Catalogo.ASIGNATURA, id, c.activo());
  }

  @GetMapping("/docentes")
  List<Responsables.Docente> docentes() {
    return responsables.docentes();
  }

  @GetMapping("/responsables")
  List<Responsables.Responsable> responsables(@RequestParam int periodo) {
    return responsables.del(periodo);
  }

  @PutMapping("/responsables")
  Responsables.Responsable asignarResponsable(@RequestBody Responsables.Asignacion a) {
    return responsables.asignar(a);
  }
}
