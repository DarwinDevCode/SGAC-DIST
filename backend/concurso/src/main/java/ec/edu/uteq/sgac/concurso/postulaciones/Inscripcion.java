package ec.edu.uteq.sgac.concurso.postulaciones;

import ec.edu.uteq.sgac.comun.errores.ReglaException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Condiciones para postular: plazo, número de postulaciones e inhabilitación (RF-013; RN-01, RN-04, RN-05). */
@Component
class Inscripcion {
  private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  /**
   * @param motivo por qué no puede postular; nulo si puede
   * @param idPostulacion la que ya tiene en la convocatoria
   * @param idCarrera la que indicó al crear su cuenta
   */
  @Schema(name = "CondicionesDeInscripcion")
  record Condiciones(@Schema(nullable = true) String motivo, @Schema(nullable = true) Integer idPostulacion, @Schema(nullable = true) Integer idCarrera, List<CarreraActiva> carreras) {}

  @Schema(name = "CarreraActiva")
  record CarreraActiva(int id, String nombre) {}

  private record Situacion(String estado, LocalDate desde, LocalDate hasta, LocalDate hoy, int maximo, int activas, Integer ultima, boolean inhabilitado) {}

  private final JdbcClient jdbc;

  Inscripcion(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(readOnly = true)
  Condiciones condiciones(int idConvocatoria, int idEstudiante) {
    Situacion s = situacion(idConvocatoria, idEstudiante);
    Integer carrera = jdbc.sql("SELECT id_carrera FROM academico.estudiante WHERE id_estudiante = :id").param("id", idEstudiante).query(Integer.class).optional().orElse(null);
    var carreras = jdbc.sql("SELECT id_carrera AS id, nombre FROM academico.carrera WHERE activo ORDER BY nombre").query(CarreraActiva.class).list();
    return new Condiciones(motivo(s), s.ultima(), carrera, carreras);
  }

  /** Lanza la causa si no puede postular. Antes debe haberse bloqueado al estudiante, para contar bien dos envíos simultáneos. */
  void exigir(int idConvocatoria, int idEstudiante) {
    String motivo = motivo(situacion(idConvocatoria, idEstudiante));
    if (motivo != null) throw ReglaException.conflicto(motivo);
  }

  private static String motivo(Situacion s) {
    if (s.hoy().isBefore(s.desde())) return "La inscripción empieza el " + FECHA.format(s.desde()) + ".";
    if (!s.estado().equals("PUBLICADA") || s.hoy().isAfter(s.hasta())) return "La inscripción terminó el " + FECHA.format(s.hasta()) + ".";
    if (s.inhabilitado()) return "No puedes postular porque perdiste una ayudantía (Art. 31 del reglamento).";
    if (s.activas() >= s.maximo()) {
      return s.maximo() == 1 ? "Ya tienes una postulación en esta convocatoria." : "Ya tienes las " + s.maximo() + " postulaciones que admite la convocatoria.";
    }
    return null;
  }

  private Situacion situacion(int idConvocatoria, int idEstudiante) {
    return jdbc.sql("""
        SELECT c.estado, c.inscripcion_desde AS desde, c.inscripcion_hasta AS hasta, soporte.fn_fecha_local() AS hoy, v.max_postulaciones AS maximo,
               count(p.id_postulacion) AS activas, max(p.id_postulacion) AS ultima, seleccion.fn_inhabilitado(:estudiante, soporte.fn_fecha_local()) AS inhabilitado
          FROM seleccion.convocatoria c JOIN normativa.version_normativa v USING (id_version)
          LEFT JOIN seleccion.oferta o USING (id_convocatoria)
          LEFT JOIN seleccion.postulacion p ON p.id_oferta = o.id_oferta AND p.id_estudiante = :estudiante AND p.estado NOT IN ('DESISTIDA', 'ANULADA')
         WHERE c.id_convocatoria = :id AND c.estado <> 'BORRADOR' GROUP BY c.id_convocatoria, v.id_version""")
        .param("estudiante", idEstudiante).param("id", idConvocatoria).query(Situacion.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La convocatoria no existe o no puedes verla."));
  }
}
