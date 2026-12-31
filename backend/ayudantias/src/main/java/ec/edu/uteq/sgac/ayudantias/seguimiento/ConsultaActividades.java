package ec.edu.uteq.sgac.ayudantias.seguimiento;

import com.fasterxml.jackson.annotation.JsonFormat;
import ec.edu.uteq.sgac.ayudantias.designacion.Alcance;
import ec.edu.uteq.sgac.comun.archivos.Archivos;
import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.Roles;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Actividades de las ayudantías de quien consulta, y sus horas (CU-35 a CU-37; RNF-019). */
@Service
public class ConsultaActividades {

  @Schema(name = "EstadoActividad", enumAsRef = true)
  public enum Estado { PENDIENTE, APROBADA, OBSERVADA }

  @Schema(name = "ModalidadDeActividad", enumAsRef = true)
  public enum Modalidad { PRESENCIAL, VIRTUAL }

  @Schema(name = "ResumenActividad")
  public record Resumen(int id, int idAyudantia, String estudiante, String asignatura, LocalDate fecha, @Schema(type = "string") @JsonFormat(pattern = "HH:mm") LocalTime horaInicio,
      @Schema(type = "string") @JsonFormat(pattern = "HH:mm") LocalTime horaFin, BigDecimal horas, Modalidad modalidad, String tipo, String tema, Estado estado, int evidencias, int revision) {}

  @Schema(name = "Evidencia")
  public record Evidencia(int id, String nombre, long tamano) {}

  /**
   * @param observacion la última del docente; se conserva mientras la actividad corregida espera otra revisión
   * @param cierre por qué una observada ya no puede corregirse, si el informe de su período está aprobado
   * @param editable si quien consulta puede corregirla
   */
  @Schema(name = "Actividad")
  public record Detalle(int id, int idAyudantia, String estudiante, String asignatura, LocalDate fecha, @Schema(type = "string") @JsonFormat(pattern = "HH:mm") LocalTime horaInicio,
      @Schema(type = "string") @JsonFormat(pattern = "HH:mm") LocalTime horaFin, BigDecimal horas, Modalidad modalidad, int idTipoActividad, String tipo, String tema,
      @Schema(nullable = true) String descripcion, @Schema(nullable = true) Integer numAsistentes, Estado estado, @Schema(nullable = true) String observacion, @Schema(nullable = true) String revisor,
      @Schema(nullable = true) OffsetDateTime revisadaEn, OffsetDateTime registradaEn, List<Evidencia> evidencias, @Schema(nullable = true) String cierre, boolean editable, int revision) {}

  private record Fila(int id, int idAyudantia, String estudiante, String asignatura, LocalDate fecha, LocalTime horaInicio, LocalTime horaFin, BigDecimal horas, Modalidad modalidad, int idTipoActividad,
      String tipo, String tema, String descripcion, Integer numAsistentes, Estado estado, String observacion, String revisor, OffsetDateTime revisadaEn, OffsetDateTime registradaEn, boolean certificada, int revision) {}

  /** @param semana su lunes */
  @Schema(name = "SemanaDeAvance")
  public record SemanaDeAvance(LocalDate semana, BigDecimal planificadas, BigDecimal registradas, BigDecimal aprobadas) {}

  /** Horas de toda la ayudantía y de cada semana con movimiento (RF-031). */
  @Schema(name = "Avance")
  public record Avance(BigDecimal planificadas, BigDecimal registradas, BigDecimal aprobadas, List<SemanaDeAvance> semanas) {}

  static final String ACTIVIDADES = """
      \sFROM ayudantia.actividad x JOIN ayudantia.ayudantia a USING (id_ayudantia) JOIN ayudantia.tipo_actividad y USING (id_tipo_actividad) JOIN seleccion.postulacion p USING (id_postulacion)
       JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN academico.asignatura s USING (id_asignatura)
       JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante WHERE\s""";
  static final String RESUMEN = """
      SELECT x.id_actividad AS id, a.id_ayudantia, u.nombres || ' ' || u.apellidos AS estudiante, s.nombre AS asignatura, x.fecha, x.hora_inicio, x.hora_fin, x.horas, x.modalidad, y.nombre AS tipo,
             x.tema, x.estado, (SELECT count(*) FROM ayudantia.evidencia e WHERE e.id_actividad = x.id_actividad) AS evidencias, x.revision""";

  private final JdbcClient jdbc;
  private final AyudantiaPropia ayudantias;
  private final Archivos archivos;

  ConsultaActividades(JdbcClient jdbc, AyudantiaPropia ayudantias, Archivos archivos) {
    this.jdbc = jdbc;
    this.ayudantias = ayudantias;
    this.archivos = archivos;
  }

  /** Las que esperan revisión van de la más antigua a la más reciente; las demás, al revés. */
  @Transactional(readOnly = true)
  public Pagina<Resumen> listar(Integer idAyudantia, Estado estado, int pagina, int tamano) {
    var filtro = new StringBuilder(ACTIVIDADES).append(Alcance.condicion());
    Map<String, Object> valores = Alcance.valores();
    if (idAyudantia != null) {
      filtro.append(" AND a.id_ayudantia = :ayudantia");
      valores.put("ayudantia", idAyudantia);
    }
    if (estado != null) {
      filtro.append(" AND x.estado = :estado");
      valores.put("estado", estado.name());
    }
    int numero = Math.max(0, pagina);
    int filas = Pagina.tamanoValido(tamano);
    long total = jdbc.sql("SELECT count(*)" + filtro).params(valores).query(Long.class).single();
    String orden = estado == Estado.PENDIENTE ? " ORDER BY x.fecha, x.hora_inicio, x.id_actividad" : " ORDER BY x.fecha DESC, x.hora_inicio DESC, x.id_actividad";
    var contenido = jdbc.sql(RESUMEN + filtro + orden + " LIMIT :filas OFFSET :desde").params(valores).param("filas", filas).param("desde", (long) numero * filas).query(Resumen.class).list();
    return new Pagina<>(contenido, numero, filas, total);
  }

  @Transactional(readOnly = true)
  public Detalle obtener(int id) {
    Fila f = jdbc.sql("""
        SELECT x.id_actividad AS id, a.id_ayudantia, u.nombres || ' ' || u.apellidos AS estudiante, s.nombre AS asignatura, x.fecha, x.hora_inicio, x.hora_fin, x.horas, x.modalidad,
               x.id_tipo_actividad, y.nombre AS tipo, x.tema, x.descripcion, x.num_asistentes, x.estado, x.observacion,
               (SELECT concat_ws(' ', d.titulo, d.nombres, d.apellidos) FROM seguridad.usuario d WHERE d.id_usuario = x.id_docente) AS revisor, x.revisada_en, x.registrada_en,
               EXISTS (SELECT 1 FROM ayudantia.certificado f WHERE f.id_ayudantia = a.id_ayudantia AND f.emitido_en IS NOT NULL) AS certificada, x.revision
        """ + ACTIVIDADES + Alcance.condicion() + " AND x.id_actividad = :id").params(Alcance.valores()).param("id", id).query(Fila.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La actividad no existe."));
    var evidencias = jdbc.sql("SELECT id_archivo AS id, nombre_original AS nombre, tamano_bytes AS tamano FROM ayudantia.evidencia JOIN soporte.archivo USING (id_archivo) WHERE id_actividad = :id ORDER BY id_archivo")
        .param("id", id).query(Evidencia.class).list();
    String cierre = f.estado() != Estado.OBSERVADA ? null : ayudantias.informeAprobado(ayudantias.obtener(f.idAyudantia()), f.fecha()).map(Actividades::cerrada).orElse(null);
    boolean editable = UsuarioActual.obligatorio().rol().equals(Roles.ESTUDIANTE) && f.estado() != Estado.APROBADA && cierre == null && !f.certificada();
    return new Detalle(f.id(), f.idAyudantia(), f.estudiante(), f.asignatura(), f.fecha(), f.horaInicio(), f.horaFin(), f.horas(), f.modalidad(), f.idTipoActividad(), f.tipo(), f.tema(),
        f.descripcion(), f.numAsistentes(), f.estado(), f.observacion(), f.revisor(), f.revisadaEn(), f.registradaEn(), evidencias, cierre, editable, f.revision());
  }

  @Transactional(readOnly = true)
  public Archivos.Contenido evidencia(int id, int idArchivo) {
    if (obtener(id).evidencias().stream().noneMatch(e -> e.id() == idArchivo)) throw ReglaException.noEncontrado("El archivo no existe.");
    return archivos.leer(idArchivo);
  }

  @Transactional(readOnly = true)
  public Avance avance(int idAyudantia) {
    var semanas = jdbc.sql("SELECT semana, planificadas, registradas, aprobadas FROM ayudantia.v_horas_semana WHERE id_ayudantia = :id ORDER BY semana")
        .param("id", ayudantias.obtener(idAyudantia).id()).query(SemanaDeAvance.class).list();
    return new Avance(sumar(semanas, SemanaDeAvance::planificadas), sumar(semanas, SemanaDeAvance::registradas), sumar(semanas, SemanaDeAvance::aprobadas), semanas);
  }

  private static BigDecimal sumar(List<SemanaDeAvance> semanas, java.util.function.Function<SemanaDeAvance, BigDecimal> horas) {
    return semanas.stream().map(horas).reduce(BigDecimal.ZERO, BigDecimal::add);
  }
}
