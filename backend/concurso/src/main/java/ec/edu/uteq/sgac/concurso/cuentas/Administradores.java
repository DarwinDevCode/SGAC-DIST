package ec.edu.uteq.sgac.concurso.cuentas;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Quiénes reciben los avisos de operación. Solo Concurso conserva una copia de los roles. */
@Repository
public class Administradores {
  private final JdbcClient jdbc;

  Administradores(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public List<Integer> activos() {
    return jdbc.sql("""
        SELECT DISTINCT u.id_usuario FROM seguridad.usuario u JOIN seguridad.usuario_rol a USING (id_usuario) JOIN seguridad.rol r USING (id_rol)
         WHERE r.codigo = 'ADMINISTRADOR' AND u.estado = 'ACTIVO' AND (a.hasta IS NULL OR a.hasta > soporte.fn_fecha_local())
         ORDER BY u.id_usuario""").query(Integer.class).list();
  }
}
