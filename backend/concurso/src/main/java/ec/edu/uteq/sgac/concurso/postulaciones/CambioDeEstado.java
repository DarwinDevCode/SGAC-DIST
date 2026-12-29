package ec.edu.uteq.sgac.concurso.postulaciones;

import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Estado;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Único lugar donde una postulación cambia de estado: guarda el motivo y deja el evento para avisar al estudiante (RF-018). */
@Component
public class CambioDeEstado {
  private record DatosEvento(int idPostulacion, String asignatura, String convocatoria, Estado estado, List<Integer> destinatarios) {}

  private record Fila(String asignatura, String convocatoria, int idEstudiante) {}

  private final JdbcClient jdbc;
  private final BandejaSalida bandeja;

  CambioDeEstado(JdbcClient jdbc, BandejaSalida bandeja) {
    this.jdbc = jdbc;
    this.bandeja = bandeja;
  }

  /** Al retirar las asignaturas. Devuelve a quiénes afecta; no deja evento porque el aviso es el del retiro (RF-058). */
  @Transactional(propagation = Propagation.MANDATORY)
  public List<Integer> anular(List<Integer> ofertas, String motivo) {
    return jdbc.sql("""
        UPDATE seleccion.postulacion SET estado = 'ANULADA', motivo_estado = :motivo, revision = revision + 1
         WHERE id_oferta IN (:ofertas) AND estado NOT IN ('DESISTIDA', 'ANULADA') RETURNING id_estudiante""")
        .param("motivo", motivo).param("ofertas", ofertas).query(Integer.class).list().stream().distinct().sorted().toList();
  }

  /** Al cerrar la calificación. No deja evento: el estudiante conoce el resultado cuando se publica (RF-026). */
  @Transactional(propagation = Propagation.MANDATORY)
  public void consolidar(int id, Estado resultado) {
    for (Estado e : List.of(Estado.CALIFICADA, resultado)) {
      jdbc.sql("UPDATE seleccion.postulacion SET estado = :estado, revision = revision + 1 WHERE id_postulacion = :id").param("estado", e.name()).param("id", id).update();
    }
  }

  /** Con una corrección ya registrada (RN-27). No deja evento: si los resultados son públicos, sale uno con el nuevo orden. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void corregir(int id, Estado resultado) {
    jdbc.sql("UPDATE seleccion.postulacion SET estado = :estado, revision = revision + 1 WHERE id_postulacion = :id").param("estado", resultado.name()).param("id", id).update();
  }

  /** Quien llama ya bloqueó la postulación y comprobó que el cambio procede. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void registrar(int id, Estado estado, String motivo) {
    Fila f = jdbc.sql("""
        UPDATE seleccion.postulacion p SET estado = :estado, motivo_estado = :motivo, revision = p.revision + 1
          FROM seleccion.oferta o JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN academico.asignatura a USING (id_asignatura)
         WHERE p.id_postulacion = :id AND o.id_oferta = p.id_oferta RETURNING a.nombre AS asignatura, c.nombre AS convocatoria, p.id_estudiante""")
        .param("estado", estado.name()).param("motivo", motivo).param("id", id).query(Fila.class).single();
    bandeja.registrar(Topologia.POSTULACION_ESTADO_CAMBIADO, "seleccion.postulacion", id, new DatosEvento(id, f.asignatura(), f.convocatoria(), estado, List.of(f.idEstudiante())));
  }
}
