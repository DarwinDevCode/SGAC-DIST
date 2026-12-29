package ec.edu.uteq.sgac.avisos.avisos;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Convierte los eventos en avisos para cada destinatario. */
@Repository
public class RegistroDeAvisos {

  public record CarreraAnterior(String asignatura, String convocatoria, String carreraAnterior, List<Integer> destinatarios) {}

  private final JdbcClient jdbc;

  RegistroDeAvisos(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void carreraAnterior(UUID evento, CarreraAnterior d) {
    registrar(evento, d.destinatarios(), "Una asignatura ofertada cambió de carrera", """
        La asignatura %s cambió de carrera, pero su oferta en la convocatoria %s quedó con la carrera anterior (%s). \
        Revisa la oferta con el coordinador.""".formatted(d.asignatura(), d.convocatoria(), d.carreraAnterior()));
  }

  /** Un mismo evento deja como máximo un aviso a cada persona. */
  private void registrar(UUID evento, List<Integer> destinatarios, String titulo, String mensaje) {
    for (int destinatario : destinatarios) {
      jdbc.sql("""
          INSERT INTO soporte.aviso (id_evento, id_usuario, titulo, mensaje) VALUES (:evento, :usuario, :titulo, left(:mensaje, 500))
          ON CONFLICT (id_evento, id_usuario) DO NOTHING""")
          .param("evento", evento).param("usuario", destinatario).param("titulo", titulo).param("mensaje", mensaje).update();
    }
  }
}
