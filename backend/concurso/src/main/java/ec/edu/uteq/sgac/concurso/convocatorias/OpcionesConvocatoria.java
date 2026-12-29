package ec.edu.uteq.sgac.concurso.convocatorias;

import ec.edu.uteq.sgac.concurso.normativa.DiasLaborables;
import ec.edu.uteq.sgac.concurso.normativa.Versiones;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lo que se puede elegir al preparar una convocatoria. */
@Service
public class OpcionesConvocatoria {

  /** @param version la que rige hoy; nula si no hay ninguna activa */
  @Schema(name = "OpcionesConvocatoria")
  public record Opciones(@Schema(nullable = true) Versiones.Version version, List<Periodo> periodos, List<Asignatura> asignaturas) {}

  @Schema(name = "PeriodoDisponible")
  public record Periodo(int id, String nombre, boolean vigente) {}

  @Schema(name = "AsignaturaDisponible")
  public record Asignatura(int id, String codigo, String nombre, List<Responsable> responsables) {}

  /** Docente activo que responde por la asignatura en un período. */
  @Schema(name = "ResponsableDisponible")
  public record Responsable(int idPeriodo, String docente) {}

  private final JdbcClient jdbc;
  private final Versiones versiones;
  private final DiasLaborables dias;

  OpcionesConvocatoria(JdbcClient jdbc, Versiones versiones, DiasLaborables dias) {
    this.jdbc = jdbc;
    this.versiones = versiones;
    this.dias = dias;
  }

  @Transactional(readOnly = true)
  public DiasLaborables.Cierre cierre(LocalDate desde) {
    return dias.cierre(desde, versiones.exigirVigente().diasInscripcion());
  }

  /** Los períodos terminados no se ofrecen. */
  @Transactional(readOnly = true)
  public Opciones para(int idCarrera) {
    record Asignada(int idAsignatura, int idPeriodo, String docente) {}
    Map<Integer, List<Responsable>> responsables = jdbc.sql("""
        SELECT r.id_asignatura, r.id_periodo, concat_ws(' ', u.titulo, u.nombres, u.apellidos) AS docente
          FROM academico.responsable_asignatura r JOIN academico.asignatura a USING (id_asignatura) JOIN academico.docente d USING (id_docente)
          JOIN seguridad.usuario u ON u.id_usuario = d.id_docente
         WHERE a.id_carrera = :carrera AND d.activo""").param("carrera", idCarrera).query(Asignada.class).stream()
        .collect(Collectors.groupingBy(Asignada::idAsignatura, Collectors.mapping(a -> new Responsable(a.idPeriodo(), a.docente()), Collectors.toList())));
    record Activa(int id, String codigo, String nombre) {}
    List<Asignatura> asignaturas = jdbc.sql("""
        SELECT id_asignatura AS id, codigo, nombre FROM academico.asignatura WHERE id_carrera = :carrera AND activo ORDER BY nivel, nombre""")
        .param("carrera", idCarrera).query(Activa.class).stream()
        .map(a -> new Asignatura(a.id(), a.codigo(), a.nombre(), responsables.getOrDefault(a.id(), List.of()))).toList();
    List<Periodo> periodos = jdbc.sql("""
        SELECT id_periodo AS id, nombre, vigente FROM academico.periodo_academico WHERE fecha_fin >= soporte.fn_fecha_local() ORDER BY fecha_inicio""")
        .query(Periodo.class).list();
    return new Opciones(versiones.vigente().orElse(null), periodos, asignaturas);
  }
}
