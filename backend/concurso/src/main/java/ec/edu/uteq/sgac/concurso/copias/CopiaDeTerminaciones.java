package ec.edu.uteq.sgac.concurso.copias;

import java.time.LocalDate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Ayudantías que terminaron antes de tiempo. Con ellas se sabe quién perdió una y no puede volver a postular (RN-05). */
@Repository
class CopiaDeTerminaciones {
  record Terminada(int idAyudantia, int idPostulacion, String estado, int idCausal, LocalDate fecha) {}

  private final JdbcClient jdbc;

  CopiaDeTerminaciones(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  void aplicar(Terminada t, long secuencia) {
    int nueva = jdbc.sql("""
        INSERT INTO ayudantia.ayudantia AS a (id_ayudantia, id_postulacion, estado, secuencia_origen) VALUES (:id, :postulacion, :estado, :secuencia)
        ON CONFLICT (id_ayudantia) DO UPDATE SET estado = excluded.estado, secuencia_origen = excluded.secuencia_origen WHERE a.secuencia_origen < excluded.secuencia_origen""")
        .param("id", t.idAyudantia()).param("postulacion", t.idPostulacion()).param("estado", t.estado()).param("secuencia", secuencia).update();
    if (nueva == 0) return;
    jdbc.sql("""
        INSERT INTO ayudantia.terminacion (id_ayudantia, id_causal, fecha, secuencia_origen) VALUES (:id, :causal, :fecha, :secuencia)
        ON CONFLICT (id_ayudantia) DO UPDATE SET id_causal = excluded.id_causal, fecha = excluded.fecha, secuencia_origen = excluded.secuencia_origen""")
        .param("id", t.idAyudantia()).param("causal", t.idCausal()).param("fecha", t.fecha()).param("secuencia", secuencia).update();
  }
}
