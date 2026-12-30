package ec.edu.uteq.sgac.ayudantias.reportes;

import ec.edu.uteq.sgac.ayudantias.designacion.Alcance;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Las ayudantías de un estudiante, desde la designación hasta el certificado (CU-47; RF-042). Las postulaciones y los resultados los aporta Concurso. Solo
 * incluye lo que está al alcance de quien consulta (RNF-019).
 */
@Service
public class Historial {

  @Schema(name = "TipoDeHechoDeAyudantia", enumAsRef = true)
  public enum Tipo { DESIGNACION, INCUMPLIMIENTO, PERDIDA, FINALIZACION, INFORME_FINAL, CERTIFICADO }

  @Schema(name = "HechoDeAyudantia")
  public record Hecho(LocalDate fecha, Tipo tipo, int idAyudantia, String asignatura, String periodo, String detalle) {}

  private final JdbcClient jdbc;

  Historial(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Del más reciente al más antiguo. */
  @Transactional(readOnly = true)
  public List<Hecho> de(int idEstudiante) {
    return jdbc.sql("""
        WITH suyas AS (
          SELECT a.id_ayudantia, a.horas_semanales, a.fecha_inicio, a.designada_en, a.id_reemplaza_a, s.nombre AS asignatura, t.nombre AS periodo
            FROM ayudantia.ayudantia a JOIN seleccion.postulacion p USING (id_postulacion) JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
            JOIN academico.asignatura s USING (id_asignatura) JOIN academico.periodo_academico t USING (id_periodo) WHERE p.id_estudiante = :estudiante AND\s""" + Alcance.condicion() + """
        ), hechos AS (
          SELECT (designada_en AT TIME ZONE 'America/Guayaquil')::date AS fecha, 'DESIGNACION' AS tipo, 1 AS paso, id_ayudantia,
                 replace(trim_scale(horas_semanales)::text, '.', ',') || ' horas por semana desde el ' || to_char(fecha_inicio, 'DD/MM/YYYY') || CASE WHEN id_reemplaza_a IS NULL THEN '' ELSE ', en reemplazo de otro ayudante' END AS detalle
            FROM suyas
          UNION ALL SELECT i.fecha, 'INCUMPLIMIENTO', 2, id_ayudantia, i.descripcion FROM ayudantia.incumplimiento i JOIN suyas USING (id_ayudantia)
          UNION ALL SELECT z.fecha, k.tipo, 3, id_ayudantia, concat_ws('. ', k.descripcion, z.detalle) FROM ayudantia.terminacion z JOIN normativa.causal_terminacion k USING (id_causal) JOIN suyas USING (id_ayudantia)
          UNION ALL SELECT (f.registrado_en AT TIME ZONE 'America/Guayaquil')::date, 'INFORME_FINAL', 4, id_ayudantia,
                           concat_ws('. ', CASE WHEN f.favorable THEN 'Rendimiento favorable' ELSE 'Rendimiento no favorable' END, f.comentario) FROM ayudantia.informe_final f JOIN suyas USING (id_ayudantia)
          UNION ALL SELECT (x.emitido_en AT TIME ZONE 'America/Guayaquil')::date, 'CERTIFICADO', 5, id_ayudantia,
                           replace(trim_scale(x.horas_certificadas)::text, '.', ',') || ' horas, código ' || x.codigo FROM ayudantia.certificado x JOIN suyas USING (id_ayudantia) WHERE x.emitido_en IS NOT NULL)
        SELECT fecha, tipo, id_ayudantia, asignatura, periodo, detalle FROM hechos JOIN suyas USING (id_ayudantia) ORDER BY fecha DESC, paso DESC, id_ayudantia DESC""")
        .params(Alcance.valores()).param("estudiante", idEstudiante).query(Hecho.class).list();
  }
}
