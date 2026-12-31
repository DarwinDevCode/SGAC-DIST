package ec.edu.uteq.sgac.ayudantias.seguimiento;

import ec.edu.uteq.sgac.ayudantias.designacion.Alcance;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** La ayudantía sobre la que se trabaja, si es del estudiante o está a cargo del docente que la pide. */
@Repository
class AyudantiaPropia {

  /** @param fin último día en que hay actividades: el del período o el de su terminación */
  record Datos(int id, boolean activa, int idEstudiante, String asignatura, LocalDate inicio, LocalDate fin, BigDecimal horasSemanales, String periodicidad, boolean certificada, LocalDate hoy) {
    void exigirActiva() {
      if (!activa) throw ReglaException.conflicto("Tu ayudantía ya no está activa.");
    }
  }

  private final JdbcClient jdbc;

  AyudantiaPropia(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(readOnly = true)
  Datos obtener(int id) {
    return jdbc.sql("""
        SELECT a.id_ayudantia AS id, a.estado = 'ACTIVA' AS activa, p.id_estudiante, s.nombre AS asignatura, a.fecha_inicio AS inicio, least(t.fecha_fin, z.fecha) AS fin, a.horas_semanales,
               v.periodicidad_informe AS periodicidad, coalesce(f.emitido_en IS NOT NULL, false) AS certificada, soporte.fn_fecha_local() AS hoy
          FROM ayudantia.ayudantia a JOIN seleccion.postulacion p USING (id_postulacion) JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
          JOIN academico.asignatura s USING (id_asignatura) JOIN academico.periodo_academico t USING (id_periodo) JOIN normativa.version_normativa v USING (id_version)
          LEFT JOIN ayudantia.terminacion z ON z.id_ayudantia = a.id_ayudantia LEFT JOIN ayudantia.certificado f ON f.id_ayudantia = a.id_ayudantia
         WHERE a.id_ayudantia = :id AND\s""" + Alcance.condicion()).params(Alcance.valores()).param("id", id).query(Datos.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La ayudantía no existe."));
  }

  /** El informe aprobado que incluye ese día, como «de enero» si son mensuales o con sus fechas si no. */
  @Transactional(readOnly = true)
  Optional<String> informeAprobado(Datos a, LocalDate fecha) {
    record Informe(LocalDate desde, LocalDate hasta) {}
    return jdbc.sql("SELECT desde, hasta FROM ayudantia.informe_labores WHERE id_ayudantia = :id AND estado = 'APROBADO' AND :fecha BETWEEN desde AND hasta").param("id", a.id()).param("fecha", fecha)
        .query(Informe.class).optional().map(i -> a.periodicidad().equals("MENSUAL") ? "de " + i.desde().getMonth().getDisplayName(TextStyle.FULL, Locale.of("es"))
            : "del " + Horario.fecha(i.desde()) + " al " + Horario.fecha(i.hasta()));
  }

  /** Ordena los cambios de una misma ayudantía: su planificación, sus actividades y sus informes dependen unos de otros. */
  @Transactional(propagation = Propagation.MANDATORY)
  Datos bloquear(int id) {
    jdbc.sql("SELECT 1 FROM ayudantia.ayudantia WHERE id_ayudantia = :id FOR NO KEY UPDATE").param("id", id).query(Integer.class).optional();
    return obtener(id);
  }
}
