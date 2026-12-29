package ec.edu.uteq.sgac.acceso.catalogos;

import ec.edu.uteq.sgac.acceso.catalogos.EventosCatalogo.Catalogo;
import ec.edu.uteq.sgac.comun.errores.Errores;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Docente responsable de cada asignatura en un período (CU-09; RF-008). */
@Service
public class Responsables {

  @Schema(name = "Docente")
  public record Docente(int id, String nombres, String apellidos, String unidad) {}

  @Schema(name = "Responsable")
  public record Responsable(int idAsignatura, int idPeriodo, int idDocente, String docente) {}

  @Schema(name = "AsignacionResponsable")
  public record Asignacion(@Schema(nullable = true) Integer idAsignatura, @Schema(nullable = true) Integer idPeriodo, @Schema(nullable = true) Integer idDocente) {}

  private static final String DOCENTES = """
      SELECT d.id_docente AS id, p.nombres, p.apellidos, u.nombre AS unidad
        FROM academico.docente d
        JOIN seguridad.usuario p ON p.id_usuario = d.id_docente AND p.estado = 'ACTIVO'
        JOIN academico.unidad_academica u USING (id_unidad)
       WHERE d.activo""";
  private static final String RESPONSABLES = """
      SELECT r.id_asignatura, r.id_periodo, r.id_docente, p.apellidos || ' ' || p.nombres AS docente
        FROM academico.responsable_asignatura r JOIN seguridad.usuario p ON p.id_usuario = r.id_docente
       WHERE r.id_periodo = :periodo""";

  private final JdbcClient jdbc;
  private final EventosCatalogo eventos;

  Responsables(JdbcClient jdbc, EventosCatalogo eventos) {
    this.jdbc = jdbc;
    this.eventos = eventos;
  }

  /** Solo quienes pueden recibir una asignatura: con el rol de docente y la cuenta activa. */
  @Transactional(readOnly = true)
  public List<Docente> docentes() {
    return jdbc.sql(DOCENTES + " ORDER BY p.apellidos, p.nombres, d.id_docente").query(Docente.class).list();
  }

  @Transactional(readOnly = true)
  public List<Responsable> del(int idPeriodo) {
    return jdbc.sql(RESPONSABLES + " ORDER BY r.id_asignatura").param("periodo", idPeriodo).query(Responsable.class).list();
  }

  @Transactional
  public Responsable asignar(Asignacion a) {
    new Errores()
        .si(!existe("SELECT EXISTS (SELECT 1 FROM academico.periodo_academico WHERE id_periodo = :id)", a.idPeriodo()), "idPeriodo", "Elige el período.")
        .si(!existe("SELECT EXISTS (SELECT 1 FROM academico.asignatura WHERE id_asignatura = :id AND activo)", a.idAsignatura()), "idAsignatura", "Elige una asignatura activa.")
        .si(a.idDocente() == null || docentes().stream().noneMatch(d -> d.id() == a.idDocente()), "idDocente", "Elige un docente activo.")
        .lanzar();
    int id = jdbc.sql("""
        INSERT INTO academico.responsable_asignatura (id_asignatura, id_periodo, id_docente) VALUES (:asignatura, :periodo, :docente)
        ON CONFLICT (id_asignatura, id_periodo) DO UPDATE SET id_docente = excluded.id_docente RETURNING id_responsable""")
        .param("asignatura", a.idAsignatura()).param("periodo", a.idPeriodo()).param("docente", a.idDocente()).query(Integer.class).single();
    eventos.publicar(Catalogo.RESPONSABLE, id);
    return jdbc.sql(RESPONSABLES + " AND r.id_asignatura = :asignatura").param("periodo", a.idPeriodo()).param("asignatura", a.idAsignatura())
        .query(Responsable.class).single();
  }

  private boolean existe(String consulta, Integer id) {
    return id != null && jdbc.sql(consulta).param("id", id).query(Boolean.class).single();
  }
}
