package ec.edu.uteq.sgac.avisos.cuentas;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Copia mínima de las cuentas (ADR-005). El dueño es Acceso y nadie más la modifica. */
@Repository
public class CopiaDeCuentas {

  /** Solo lo que necesita Avisos; los demás campos del evento se ignoran (RNF-004). */
  public record Cuenta(int idUsuario, String nombres, String apellidos, String correo, String estado) {}

  private final JdbcClient jdbc;

  CopiaDeCuentas(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** La condición final descarta un cambio más antiguo que el que ya se aplicó. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void aplicar(Cuenta c, long secuencia) {
    jdbc.sql("""
        INSERT INTO seguridad.usuario AS u (id_usuario, nombres, apellidos, correo, estado, secuencia_origen)
        VALUES (:id, :nombres, :apellidos, :correo, :estado, :secuencia)
        ON CONFLICT (id_usuario) DO UPDATE SET nombres = excluded.nombres, apellidos = excluded.apellidos, correo = excluded.correo,
               estado = excluded.estado, secuencia_origen = excluded.secuencia_origen
         WHERE u.secuencia_origen < excluded.secuencia_origen""")
        .param("id", c.idUsuario()).param("nombres", c.nombres()).param("apellidos", c.apellidos()).param("correo", c.correo())
        .param("estado", c.estado()).param("secuencia", secuencia).update();
  }
}
