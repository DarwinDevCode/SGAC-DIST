package ec.edu.uteq.sgac.ayudantias.cierre;

import ec.edu.uteq.sgac.ayudantias.designacion.ConsultaAyudantias.Estado;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.seguridad.Roles;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tareas que el ayudante no cumplió (CU-40; RF-034). El docente las registra; decidir la pérdida es del coordinador. */
@Service
public class Incumplimientos {
  private static final int DESCRIPCION_MAXIMO = 500;

  @Schema(name = "NuevoIncumplimiento")
  public record Nuevo(@Schema(nullable = true) LocalDate fecha, String descripcion) {}

  /** @param total los registrados hasta ahora, con este */
  record Registrado(int idIncumplimiento, int idAyudantia, String estudiante, String asignatura, LocalDate fecha, int total, int umbral, List<Integer> coordinadores, List<Integer> decanos) {}

  private final JdbcClient jdbc;
  private final Expediente expediente;
  private final BandejaSalida bandeja;

  Incumplimientos(JdbcClient jdbc, Expediente expediente, BandejaSalida bandeja) {
    this.jdbc = jdbc;
    this.expediente = expediente;
    this.bandeja = bandeja;
  }

  @Transactional
  public void registrar(int id, Nuevo n) {
    var a = expediente.bloquear(id);
    if (a.estado() != Estado.ACTIVA) throw ReglaException.conflicto("La ayudantía ya terminó.");
    if (a.hoy().isBefore(a.inicio())) throw ReglaException.conflicto("La ayudantía empieza el " + Fechas.DIA.format(a.inicio()) + ".");
    new Errores().si(n.fecha() == null, "fecha", "Indica la fecha.")
        .si(n.fecha() != null && (n.fecha().isBefore(a.inicio()) || n.fecha().isAfter(a.hasta())), "fecha", Fechas.entre(a.inicio(), a.hasta()))
        .texto(n.descripcion(), DESCRIPCION_MAXIMO, "descripcion", "Describe la tarea que no se cumplió.").lanzar();
    int incumplimiento = jdbc.sql("INSERT INTO ayudantia.incumplimiento (id_ayudantia, id_docente, fecha, descripcion) VALUES (:id, :docente, :fecha, :descripcion) RETURNING id_incumplimiento")
        .param("id", id).param("docente", UsuarioActual.obligatorio().id()).param("fecha", n.fecha()).param("descripcion", n.descripcion().strip()).query(Integer.class).single();
    int total = jdbc.sql("SELECT count(*) FROM ayudantia.incumplimiento WHERE id_ayudantia = :id").param("id", id).query(Integer.class).single();
    bandeja.registrar(Topologia.INCUMPLIMIENTO_REGISTRADO, "ayudantia.incumplimiento", incumplimiento, new Registrado(incumplimiento, id, a.estudiante(), a.asignatura(), n.fecha(), total, a.umbral(),
        conRol(Roles.COORDINADOR, "a.id_carrera", a.idCarrera()), conRol(Roles.DECANO, "a.id_unidad", a.idUnidad())));
  }

  private List<Integer> conRol(String rol, String ambito, int valor) {
    return jdbc.sql("""
        SELECT DISTINCT u.id_usuario FROM seguridad.usuario u JOIN seguridad.usuario_rol a USING (id_usuario) JOIN seguridad.rol r USING (id_rol)
         WHERE r.codigo = :rol AND u.estado = 'ACTIVO' AND a.desde <= soporte.fn_fecha_local() AND (a.hasta IS NULL OR a.hasta > soporte.fn_fecha_local())
           AND\s""" + ambito + " = :valor ORDER BY u.id_usuario").param("rol", rol).param("valor", valor).query(Integer.class).list();
  }
}
