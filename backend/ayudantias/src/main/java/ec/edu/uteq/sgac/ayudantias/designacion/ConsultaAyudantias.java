package ec.edu.uteq.sgac.ayudantias.designacion;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.Roles;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ayudantías y ganadores por designar. El coordinador ve los de su carrera; el estudiante, solo las suyas (RNF-019). */
@Service
public class ConsultaAyudantias {

  @Schema(name = "EstadoAyudantia", enumAsRef = true)
  public enum Estado { ACTIVA, FINALIZADA, FINALIZADA_ANTICIPADA, TERMINADA_PERDIDA }

  @Schema(name = "ResumenAyudantia")
  public record Resumen(int id, String estudiante, String asignatura, String periodo, String docente, BigDecimal horasSemanales, Estado estado) {}

  @Schema(name = "GanadorPorDesignar")
  public record PorDesignar(int idPostulacion, String estudiante, String asignatura, String convocatoria, BigDecimal puntaje) {}

  @Schema(name = "PersonaDeAyudantia")
  public record Persona(int id, String nombre) {}

  @Schema(name = "ModalidadDeAyudantia")
  public record Modalidad(int id, String nombre, BigDecimal horasMin, BigDecimal horasMax) {}

  /**
   * Datos con los que se propone la designación.
   *
   * @param modalidades las del reglamento de la convocatoria para las que se verificaron los requisitos del ganador
   * @param idDocente el responsable de la asignatura en el período, si está registrado
   * @param impedimento por qué no se puede designar ahora; nulo si se puede
   */
  @Schema(name = "PropuestaDeDesignacion")
  public record Propuesta(int idPostulacion, String estudiante, String asignatura, String convocatoria, String periodo, LocalDate periodoDesde, LocalDate periodoHasta,
      BigDecimal puntaje, List<Modalidad> modalidades, int idModalidad, BigDecimal horasSemanales, List<Persona> docentes, @Schema(nullable = true) Integer idDocente,
      LocalDate fechaInicio, @Schema(nullable = true) String impedimento) {}

  /** @param hasta primer día en que ya no es responsable, con el motivo del cambio */
  @Schema(name = "DocenteDeAyudantia")
  public record Docente(int idDocente, String nombre, LocalDate desde, @Schema(nullable = true) LocalDate hasta, @Schema(nullable = true) String motivo) {}

  /** @param desde primera fecha en que puede empezar otro docente */
  @Schema(name = "CambioDeDocentePosible")
  public record CambioPosible(LocalDate desde, LocalDate hasta, List<Persona> docentes) {}

  /**
   * @param docente el responsable de hoy o, si aún no empieza, el primero
   * @param resultadoCorregido el resultado del concurso se corrigió después de designarlo y ya no es ganador (RF-061)
   * @param cambio nulo si quien consulta no puede cambiar al docente
   */
  @Schema(name = "Ayudantia")
  public record Detalle(int id, Estado estado, String estudiante, String correo, String asignatura, String carrera, String convocatoria, String periodo, LocalDate periodoHasta,
      String modalidad, BigDecimal horasSemanales, LocalDate fechaInicio, String designadaPor, OffsetDateTime designadaEn, String docente, List<Docente> docentes,
      boolean resultadoCorregido, @Schema(nullable = true) CambioPosible cambio) {}

  private record Fila(int id, Estado estado, String estudiante, String correo, String asignatura, String carrera, String convocatoria, String periodo, LocalDate periodoHasta,
      String modalidad, BigDecimal horasSemanales, LocalDate fechaInicio, String designadaPor, OffsetDateTime designadaEn, boolean resultadoCorregido, int idUnidad) {}

  private record Ganador(int idPostulacion, int idOferta, int idEstudiante, String estudiante, String asignatura, String convocatoria, String periodo, LocalDate periodoDesde, LocalDate periodoHasta,
      BigDecimal puntaje, int idModalidad, BigDecimal horasSemanales, int cupos, int idVersion, boolean practicaLaboral, int idPeriodo, int maxAyudantias, int idUnidad, LocalDate hoy,
      Integer idResponsable) {}

  private static final String CONCURSO = """
       JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN academico.asignatura s USING (id_asignatura)
       JOIN academico.periodo_academico t USING (id_periodo) JOIN academico.carrera k ON k.id_carrera = c.id_carrera JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante
      WHERE\s""";
  private static final String AYUDANTIAS = " FROM ayudantia.ayudantia a JOIN seleccion.postulacion p USING (id_postulacion)" + CONCURSO;
  private static final String GANADORES = " FROM seleccion.postulacion p" + CONCURSO + """
      p.estado = 'GANADORA' AND c.estado = 'RESULTADOS_PUBLICADOS' AND c.id_carrera = :ambito
       AND NOT EXISTS (SELECT 1 FROM ayudantia.ayudantia a WHERE a.id_postulacion = p.id_postulacion)
       AND t.fecha_fin >= soporte.fn_fecha_local()""";
  /** El primero que no ha terminado: así también sirve para una ayudantía que empieza después o para un cambio programado. */
  private static final String DOCENTE_ACTUAL = """
      (SELECT concat_ws(' ', d.titulo, d.nombres, d.apellidos) FROM ayudantia.asignacion_docente x JOIN seguridad.usuario d ON d.id_usuario = x.id_docente
        WHERE x.id_ayudantia = a.id_ayudantia AND (x.hasta IS NULL OR x.hasta > soporte.fn_fecha_local()) ORDER BY x.desde LIMIT 1)""";

  private final JdbcClient jdbc;

  ConsultaAyudantias(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(readOnly = true)
  public Pagina<Resumen> listar(Integer idPeriodo, Estado estado, String buscar, int pagina, int tamano) {
    var filtro = new StringBuilder(AYUDANTIAS).append(alcance());
    Map<String, Object> valores = ambito();
    if (idPeriodo != null) agregar(filtro, valores, " AND c.id_periodo = :periodo", "periodo", idPeriodo);
    if (estado != null) agregar(filtro, valores, " AND a.estado = :estado", "estado", estado.name());
    buscarEstudiante(filtro, valores, buscar);
    return pagina("a.id_ayudantia AS id, " + NOMBRE + ", s.nombre AS asignatura, t.nombre AS periodo, " + DOCENTE_ACTUAL + " AS docente, a.horas_semanales, a.estado",
        filtro, "t.fecha_inicio DESC, s.nombre, u.apellidos, u.nombres, a.id_ayudantia", valores, pagina, tamano, Resumen.class);
  }

  /** Ganadores publicados que aún no tienen ayudantía, en períodos que no han terminado (RN-12). */
  @Transactional(readOnly = true)
  public Pagina<PorDesignar> porDesignar(String buscar, int pagina, int tamano) {
    var filtro = new StringBuilder(GANADORES);
    Map<String, Object> valores = ambito();
    buscarEstudiante(filtro, valores, buscar);
    return pagina("p.id_postulacion, " + NOMBRE + ", s.nombre AS asignatura, c.nombre AS convocatoria, " + PUNTAJE,
        filtro, "t.fecha_inicio DESC, c.id_convocatoria DESC, s.nombre, u.apellidos, u.nombres", valores, pagina, tamano, PorDesignar.class);
  }

  @Transactional(readOnly = true)
  public Propuesta propuesta(int idPostulacion) {
    Ganador g = jdbc.sql("SELECT p.id_postulacion, p.id_oferta, p.id_estudiante, u.nombres || ' ' || u.apellidos AS estudiante, s.nombre AS asignatura, c.nombre AS convocatoria, " + PUNTAJE + """
        , t.nombre AS periodo, t.fecha_inicio AS periodo_desde, t.fecha_fin AS periodo_hasta, o.id_modalidad, o.horas_semanales, o.cupos, c.id_version, p.practica_laboral, c.id_periodo,
               (SELECT max_ayudantias FROM normativa.version_normativa n WHERE n.id_version = c.id_version) AS max_ayudantias, k.id_unidad, soporte.fn_fecha_local() AS hoy,
               (SELECT id_docente FROM academico.responsable_asignatura r WHERE r.id_asignatura = o.id_asignatura AND r.id_periodo = c.id_periodo LIMIT 1) AS id_responsable
        """ + GANADORES + " AND p.id_postulacion = :id").params(ambito()).param("id", idPostulacion).query(Ganador.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("Este ganador ya fue designado o no está en tu carrera."));
    var modalidades = jdbc.sql("SELECT id_modalidad AS id, nombre, horas_min, horas_max FROM normativa.modalidad WHERE id_version = :version AND (:practica OR NOT practica_laboral) ORDER BY id_modalidad")
        .param("version", g.idVersion()).param("practica", g.practicaLaboral()).query(Modalidad.class).list();
    var docentes = docentes(g.idUnidad());
    Integer docente = docentes.stream().map(Persona::id).filter(d -> d.equals(g.idResponsable())).findFirst().orElse(null);
    LocalDate inicio = g.hoy().isAfter(g.periodoDesde()) ? g.hoy() : g.periodoDesde();
    return new Propuesta(g.idPostulacion(), g.estudiante(), g.asignatura(), g.convocatoria(), g.periodo(), g.periodoDesde(), g.periodoHasta(), g.puntaje(), modalidades, g.idModalidad(),
        g.horasSemanales(), docentes, docente, inicio, impedimento(g.idOferta(), g.cupos(), g.idEstudiante(), g.idPeriodo(), g.maxAyudantias()));
  }

  @Transactional(readOnly = true)
  public Detalle obtener(int id) {
    Fila f = jdbc.sql("""
        SELECT a.id_ayudantia AS id, a.estado, u.nombres || ' ' || u.apellidos AS estudiante, u.correo, s.nombre AS asignatura, k.nombre AS carrera, c.nombre AS convocatoria, t.nombre AS periodo,
               t.fecha_fin AS periodo_hasta, (SELECT nombre FROM normativa.modalidad m WHERE m.id_modalidad = a.id_modalidad) AS modalidad, a.horas_semanales, a.fecha_inicio,
               (SELECT concat_ws(' ', d.titulo, d.nombres, d.apellidos) FROM seguridad.usuario d WHERE d.id_usuario = a.id_designada_por) AS designada_por, a.designada_en,
               a.id_reemplaza_a IS NULL AND p.estado <> 'GANADORA' AS resultado_corregido, k.id_unidad
        """ + AYUDANTIAS + alcance() + " AND a.id_ayudantia = :id").params(ambito()).param("id", id).query(Fila.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La ayudantía no existe."));
    boolean coordina = coordina();
    List<Docente> docentes = jdbc.sql("""
        SELECT x.id_docente, concat_ws(' ', d.titulo, d.nombres, d.apellidos) AS nombre, x.desde, x.hasta, CASE WHEN :coordina THEN x.motivo_cambio END AS motivo
          FROM ayudantia.asignacion_docente x JOIN seguridad.usuario d ON d.id_usuario = x.id_docente WHERE x.id_ayudantia = :id ORDER BY x.desde""")
        .param("id", id).param("coordina", coordina).query(Docente.class).list();
    String actual = jdbc.sql("SELECT " + DOCENTE_ACTUAL + " FROM ayudantia.ayudantia a WHERE id_ayudantia = :id").param("id", id).query(String.class).single();
    return new Detalle(f.id(), f.estado(), f.estudiante(), f.correo(), f.asignatura(), f.carrera(), f.convocatoria(), f.periodo(), f.periodoHasta(), f.modalidad(), f.horasSemanales(), f.fechaInicio(),
        f.designadaPor(), f.designadaEn(), actual, docentes, coordina && f.resultadoCorregido(), coordina ? cambio(f, docentes.getLast()) : null);
  }

  private CambioPosible cambio(Fila f, Docente ultimo) {
    LocalDate desde = ultimo.desde().plusDays(1);
    if (f.estado() != Estado.ACTIVA || desde.isAfter(f.periodoHasta())) return null;
    return new CambioPosible(desde, f.periodoHasta(), docentes(f.idUnidad()).stream().filter(d -> d.id() != ultimo.idDocente()).toList());
  }

  /** Docentes activos de la facultad. */
  private List<Persona> docentes(int idUnidad) {
    return jdbc.sql("""
        SELECT u.id_usuario AS id, concat_ws(' ', u.apellidos, u.nombres) AS nombre FROM academico.docente d JOIN seguridad.usuario u ON u.id_usuario = d.id_docente
         WHERE d.activo AND u.estado = 'ACTIVO' AND d.id_unidad = :unidad ORDER BY u.apellidos, u.nombres""").param("unidad", idUnidad).query(Persona.class).list();
  }

  private String impedimento(int idOferta, int cupos, int idEstudiante, int idPeriodo, int maxAyudantias) {
    record Activas(int enAsignatura, int delEstudiante) {}
    Activas a = jdbc.sql("""
        SELECT count(*) FILTER (WHERE p.id_oferta = :oferta) AS en_asignatura, count(*) FILTER (WHERE p.id_estudiante = :estudiante AND c.id_periodo = :periodo) AS del_estudiante
          FROM ayudantia.ayudantia a JOIN seleccion.postulacion p USING (id_postulacion) JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
         WHERE a.estado = 'ACTIVA' AND (p.id_oferta = :oferta OR p.id_estudiante = :estudiante)""")
        .param("oferta", idOferta).param("estudiante", idEstudiante).param("periodo", idPeriodo).query(Activas.class).single();
    if (a.delEstudiante() >= maxAyudantias) {
      return maxAyudantias == 1 ? "Ya tiene una ayudantía activa en este período." : "Ya tiene las " + maxAyudantias + " ayudantías activas que se permiten por período.";
    }
    return a.enAsignatura() >= cupos ? "Los cupos de la asignatura ya están ocupados." : null;
  }

  private static final String NOMBRE = "u.apellidos || ' ' || u.nombres AS estudiante";
  private static final String PUNTAJE = "(SELECT puntaje_total FROM seleccion.resultado r WHERE r.id_postulacion = p.id_postulacion) AS puntaje";

  private <T> Pagina<T> pagina(String columnas, StringBuilder filtro, String orden, Map<String, Object> valores, int pagina, int tamano, Class<T> tipo) {
    int numero = Math.max(0, pagina);
    int filas = Pagina.tamanoValido(tamano);
    long total = jdbc.sql("SELECT count(*)" + filtro).params(valores).query(Long.class).single();
    var contenido = jdbc.sql("SELECT " + columnas + filtro + " ORDER BY " + orden + " LIMIT :filas OFFSET :desde")
        .params(valores).param("filas", filas).param("desde", (long) numero * filas).query(tipo).list();
    return new Pagina<>(contenido, numero, filas, total);
  }

  private static void buscarEstudiante(StringBuilder filtro, Map<String, Object> valores, String buscar) {
    if (buscar == null || buscar.isBlank()) return;
    agregar(filtro, valores, " AND strpos(lower(concat_ws(' ', u.apellidos, u.nombres, u.apellidos)), lower(:buscar)) > 0", "buscar", buscar.strip());
  }

  private static void agregar(StringBuilder filtro, Map<String, Object> valores, String condicion, String nombre, Object valor) {
    filtro.append(condicion);
    valores.put(nombre, valor);
  }

  private static boolean coordina() {
    return UsuarioActual.obligatorio().rol().equals(Roles.COORDINADOR);
  }

  private static String alcance() {
    return coordina() ? "c.id_carrera = :ambito" : "p.id_estudiante = :ambito";
  }

  private static Map<String, Object> ambito() {
    UsuarioActual u = UsuarioActual.obligatorio();
    // Sin carrera asignada no ve ninguna
    int ambito = coordina() ? u.idCarrera() == null ? -1 : u.idCarrera() : u.id();
    return new LinkedHashMap<>(Map.of("ambito", ambito));
  }
}
