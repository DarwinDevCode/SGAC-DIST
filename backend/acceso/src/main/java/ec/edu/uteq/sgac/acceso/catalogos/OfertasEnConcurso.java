package ec.edu.uteq.sgac.acceso.catalogos;

import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.internas.LlamadaInterna;
import ec.edu.uteq.sgac.comun.internas.LlamadaInterna.ServicioNoDisponible;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Pregunta a Concurso, dueño de las ofertas, si una asignatura ya fue ofertada. */
@Component
class OfertasEnConcurso {

  record Respuesta(Boolean tieneOfertas) {}

  private final LlamadaInterna concurso;

  OfertasEnConcurso(RestClient.Builder constructor, @Value("${sgac.concurso.url}") String url, @Value("${sgac.concurso.espera}") Duration espera) {
    this.concurso = new LlamadaInterna("concurso", constructor, url, espera);
  }

  void exigirSinOfertas(int idAsignatura) {
    Boolean tiene;
    try {
      tiene = concurso.consultar(UsuarioActual.obligatorio().token(), Respuesta.class, "/interno/asignaturas/{id}/ofertas", idAsignatura).tieneOfertas();
    } catch (ServicioNoDisponible e) {
      throw sinComprobar();
    }
    if (tiene == null) throw sinComprobar();
    if (tiene) throw ReglaException.conflicto("RF-007: la asignatura ya fue ofertada; desactívala y registra una nueva en la otra carrera");
  }

  private static ReglaException sinComprobar() {
    return new ReglaException(HttpStatus.SERVICE_UNAVAILABLE, "No se pudo comprobar si la asignatura tiene ofertas. Inténtalo más tarde.", Map.of());
  }
}
