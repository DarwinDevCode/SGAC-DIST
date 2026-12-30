package ec.edu.uteq.sgac.ayudantias.cierre;

import ec.edu.uteq.sgac.ayudantias.designacion.Alcance;
import ec.edu.uteq.sgac.ayudantias.designacion.ConsultaAyudantias.Estado;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import java.time.LocalDate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Lo que las operaciones del cierre necesitan saber de una ayudantía, si está al alcance de quien la pide. */
@Repository
class Expediente {

  /** @param umbral incumplimientos que se toleran antes de la causal de pérdida */
  record Datos(int id, Estado estado, int idPostulacion, int idEstudiante, String estudiante, String asignatura, int idVersion, int umbral, int idCarrera, int idUnidad, LocalDate inicio,
      LocalDate periodoHasta, LocalDate hoy, boolean autorizada) {
    /** Una ayudantía puede terminar antes de su primer día. */
    LocalDate desde() {
      return hoy.isBefore(inicio) ? hoy : inicio;
    }

    LocalDate hasta() {
      return hoy.isBefore(periodoHasta) ? hoy : periodoHasta;
    }

    boolean terminoAntes() {
      return estado == Estado.FINALIZADA_ANTICIPADA || estado == Estado.TERMINADA_PERDIDA;
    }
  }

  private final JdbcClient jdbc;

  Expediente(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(readOnly = true)
  Datos obtener(int id) {
    return jdbc.sql("""
        SELECT a.id_ayudantia AS id, a.estado, a.id_postulacion, p.id_estudiante, u.nombres || ' ' || u.apellidos AS estudiante, s.nombre AS asignatura, c.id_version,
               v.umbral_incumplimientos AS umbral, c.id_carrera, k.id_unidad, a.fecha_inicio AS inicio, t.fecha_fin AS periodo_hasta, soporte.fn_fecha_local() AS hoy,
               EXISTS (SELECT 1 FROM ayudantia.certificado f WHERE f.id_ayudantia = a.id_ayudantia) AS autorizada
          FROM ayudantia.ayudantia a JOIN seleccion.postulacion p USING (id_postulacion) JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
          JOIN academico.asignatura s USING (id_asignatura) JOIN academico.periodo_academico t USING (id_periodo) JOIN academico.carrera k ON k.id_carrera = c.id_carrera
          JOIN normativa.version_normativa v USING (id_version) JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante
         WHERE a.id_ayudantia = :id AND\s""" + Alcance.condicion()).params(Alcance.valores()).param("id", id).query(Datos.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La ayudantía no existe."));
  }

  /** Ordena el cierre con las actividades, los informes y los cambios de docente. */
  @Transactional(propagation = Propagation.MANDATORY)
  Datos bloquear(int id) {
    jdbc.sql("SELECT 1 FROM ayudantia.ayudantia WHERE id_ayudantia = :id FOR NO KEY UPDATE").param("id", id).query(Integer.class).optional();
    return obtener(id);
  }
}
