package ec.edu.uteq.sgac.acceso.cuentas;

import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Avisa a los demás servicios del estado completo de una cuenta. No incluye la cédula ni la contraseña (RNF-004). */
@Component
public class EventosCuenta {

  public record DatosEvento(int idUsuario, String titulo, String nombres, String apellidos, String correo, String estado,
      Docente docente, Estudiante estudiante, List<Asignacion> roles) {}

  public record Docente(int idUnidad, boolean activo) {}

  public record Estudiante(Integer idCarrera) {}

  public record Asignacion(int idUsuarioRol, String rol, Integer idUnidad, Integer idCarrera, LocalDate desde, LocalDate hasta) {}

  private final JdbcClient jdbc;
  private final BandejaSalida bandeja;

  EventosCuenta(JdbcClient jdbc, BandejaSalida bandeja) {
    this.jdbc = jdbc;
    this.bandeja = bandeja;
  }

  /** Bloquea la cuenta antes de leerla: si hay dos cambios a la vez, la secuencia mayor lleva siempre el estado más reciente. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void publicar(int id) {
    jdbc.sql("SELECT 1 FROM seguridad.usuario WHERE id_usuario = :id FOR UPDATE").param("id", id).query(Integer.class).single();
    bandeja.registrar(Topologia.CUENTA_ACTUALIZADA, "seguridad.usuario", id, estado(id));
  }

  /** Lo mismo que lleva el evento, para el servicio que aún no lo recibió. */
  @Transactional(readOnly = true)
  public DatosEvento estado(int id) {
    List<Asignacion> roles = jdbc.sql("""
        SELECT id_usuario_rol, codigo, id_unidad, id_carrera, desde, hasta FROM seguridad.usuario_rol JOIN seguridad.rol USING (id_rol)
         WHERE id_usuario = :id ORDER BY id_usuario_rol""").param("id", id)
        .query((f, i) -> new Asignacion(f.getInt(1), f.getString(2), f.getObject(3, Integer.class), f.getObject(4, Integer.class),
            f.getObject(5, LocalDate.class), f.getObject(6, LocalDate.class))).list();
    Docente docente = jdbc.sql("SELECT id_unidad, activo FROM academico.docente WHERE id_docente = :id").param("id", id)
        .query((f, i) -> new Docente(f.getInt(1), f.getBoolean(2))).optional().orElse(null);
    Estudiante estudiante = jdbc.sql("SELECT id_carrera FROM academico.estudiante WHERE id_estudiante = :id").param("id", id)
        .query((f, i) -> new Estudiante(f.getObject(1, Integer.class))).optional().orElse(null);
    return jdbc.sql("SELECT titulo, nombres, apellidos, correo, estado FROM seguridad.usuario WHERE id_usuario = :id").param("id", id)
        .query((f, i) -> new DatosEvento(id, f.getString(1), f.getString(2), f.getString(3), f.getString(4), f.getString(5), docente, estudiante, roles))
        .single();
  }
}
