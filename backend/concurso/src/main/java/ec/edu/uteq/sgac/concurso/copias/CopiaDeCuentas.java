package ec.edu.uteq.sgac.concurso.copias;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Copia de las cuentas con sus roles, y de quiénes son docentes o estudiantes. El dueño es Acceso. */
@Repository
class CopiaDeCuentas {

  record Cuenta(int idUsuario, String titulo, String nombres, String apellidos, String correo, String estado,
      Docente docente, Estudiante estudiante, List<Asignacion> roles) {}

  record Docente(int idUnidad, boolean activo) {}

  record Estudiante(Integer idCarrera) {}

  record Asignacion(int idUsuarioRol, String rol, Integer idUnidad, Integer idCarrera, LocalDate desde, LocalDate hasta) {}

  private final JdbcClient jdbc;

  CopiaDeCuentas(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  boolean tiene(int idUsuario) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM seguridad.usuario WHERE id_usuario = :id)").param("id", idUsuario).query(Boolean.class).single();
  }

  /** Un cambio más antiguo que el que ya se aplicó no hace nada: la cuenta y sus roles viajan siempre completos. */
  @Transactional(propagation = Propagation.MANDATORY)
  void aplicar(Cuenta c, long secuencia) {
    int aplicada = jdbc.sql("""
        INSERT INTO seguridad.usuario AS u (id_usuario, titulo, nombres, apellidos, correo, estado, secuencia_origen)
        VALUES (:id, :titulo, :nombres, :apellidos, :correo, :estado, :secuencia)
        ON CONFLICT (id_usuario) DO UPDATE SET titulo = excluded.titulo, nombres = excluded.nombres, apellidos = excluded.apellidos,
               correo = excluded.correo, estado = excluded.estado, secuencia_origen = excluded.secuencia_origen
         WHERE u.secuencia_origen < excluded.secuencia_origen""")
        .param("id", c.idUsuario()).param("titulo", c.titulo()).param("nombres", c.nombres()).param("apellidos", c.apellidos())
        .param("correo", c.correo()).param("estado", c.estado()).param("secuencia", secuencia).update();
    if (aplicada == 0) return;
    if (c.docente() != null) {
      jdbc.sql("""
          INSERT INTO academico.docente (id_docente, id_unidad, activo, secuencia_origen) VALUES (:id, :unidad, :activo, :secuencia)
          ON CONFLICT (id_docente) DO UPDATE SET id_unidad = excluded.id_unidad, activo = excluded.activo, secuencia_origen = excluded.secuencia_origen""")
          .param("id", c.idUsuario()).param("unidad", c.docente().idUnidad()).param("activo", c.docente().activo()).param("secuencia", secuencia).update();
    }
    if (c.estudiante() != null) {
      jdbc.sql("""
          INSERT INTO academico.estudiante (id_estudiante, id_carrera, secuencia_origen) VALUES (:id, :carrera, :secuencia)
          ON CONFLICT (id_estudiante) DO UPDATE SET id_carrera = excluded.id_carrera, secuencia_origen = excluded.secuencia_origen""")
          .param("id", c.idUsuario()).param("carrera", c.estudiante().idCarrera()).param("secuencia", secuencia).update();
    }
    jdbc.sql("DELETE FROM seguridad.usuario_rol WHERE id_usuario = :id").param("id", c.idUsuario()).update();
    for (Asignacion a : c.roles()) {
      jdbc.sql("""
          INSERT INTO seguridad.usuario_rol (id_usuario_rol, id_usuario, id_rol, id_unidad, id_carrera, desde, hasta, secuencia_origen)
          VALUES (:asignacion, :id, (SELECT id_rol FROM seguridad.rol WHERE codigo = :rol), :unidad, :carrera, :desde, :hasta, :secuencia)""")
          .param("asignacion", a.idUsuarioRol()).param("id", c.idUsuario()).param("rol", a.rol()).param("unidad", a.idUnidad())
          .param("carrera", a.idCarrera()).param("desde", a.desde()).param("hasta", a.hasta()).param("secuencia", secuencia).update();
    }
  }
}
