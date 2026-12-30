package ec.edu.uteq.sgac.ayudantias.designacion;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ayudantías y ganadores por designar. Qué ve cada rol está en {@link Alcance}. */
@Service
public class ConsultaAyudantias {

  @Schema(name = "EstadoAyudantia", enumAsRef = true)
  public enum Estado { ACTIVA, FINALIZADA, FINALIZADA_ANTICIPADA, TERMINADA_PERDIDA }

  @Schema(name = "ResumenAyudantia")
  public record Resumen(int id, String estudiante, String asignatura, String carrera, String periodo, String docente, BigDecimal horasSemanales, Estado estado, int actividadesPorRevisar,
      int informesPorRevisar) {}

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
   * @param periodoDesde primera fecha en que puede empezar: la del período o, en un reemplazo, la siguiente a la terminación
   * @param reemplazaA quien dejó el cupo, si es un reemplazo
   * @param impedimento por qué no se puede designar ahora; nulo si se puede
   */
  @Schema(name = "PropuestaDeDesignacion")
  public record Propuesta(int idPostulacion, String estudiante, String asignatura, String convocatoria, String periodo, LocalDate periodoDesde, LocalDate periodoHasta,
      BigDecimal puntaje, List<Modalidad> modalidades, int idModalidad, BigDecimal horasSemanales, List<Persona> docentes, @Schema(nullable = true) Integer idDocente,
      LocalDate fechaInicio, @Schema(nullable = true) String reemplazaA, @Schema(nullable = true) String impedimento) {}

  @Schema(name = "CandidatoDeReemplazo")
  public record Candidato(int idPostulacion, String estudiante, int posicion, BigDecimal puntaje, @Schema(nullable = true) String impedimento) {}

  /** @param estudiante quien dejó el cupo */
  @Schema(name = "Reemplazos")
  public record Reemplazos(String estudiante, String asignatura, String convocatoria, List<Candidato> candidatos) {}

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
  /** Los demás del mismo concurso que alcanzaron el mínimo, si el cupo quedó libre y nadie lo ocupa (RN-17). */
  private static final String CANDIDATOS = " FROM seleccion.postulacion p" + CONCURSO + """
      p.estado = 'NO_GANADORA' AND c.estado = 'RESULTADOS_PUBLICADOS' AND c.id_carrera = :ambito
       AND NOT EXISTS (SELECT 1 FROM ayudantia.ayudantia a WHERE a.id_postulacion = p.id_postulacion)
       AND (SELECT puntaje_total FROM seleccion.resultado r WHERE r.id_postulacion = p.id_postulacion) >= (SELECT puntaje_minimo FROM normativa.version_normativa n WHERE n.id_version = c.id_version)
       AND t.fecha_fin >= soporte.fn_fecha_local()
       AND EXISTS (SELECT 1 FROM ayudantia.ayudantia b JOIN seleccion.postulacion q USING (id_postulacion) WHERE b.id_ayudantia = :reemplaza AND q.id_oferta = p.id_oferta
                      AND b.estado IN ('FINALIZADA_ANTICIPADA', 'TERMINADA_PERDIDA') AND NOT EXISTS (SELECT 1 FROM ayudantia.ayudantia x WHERE x.id_reemplaza_a = b.id_ayudantia))""";
  private static final String DOCENTE_ACTUAL = "(SELECT concat_ws(' ', d.titulo, d.nombres, d.apellidos)" + Alcance.DOCENTE_ACTUAL;
  /** Lo que el docente tiene por revisar (CU-36 y CU-39). */
  private static final String POR_REVISAR = """
      , (SELECT count(*) FROM ayudantia.actividad x WHERE x.id_ayudantia = a.id_ayudantia AND x.estado = 'PENDIENTE') AS actividades_por_revisar,
        (SELECT count(*) FROM ayudantia.informe_labores x WHERE x.id_ayudantia = a.id_ayudantia AND x.estado = 'ENVIADO') AS informes_por_revisar""";

  private final JdbcClient jdbc;

  ConsultaAyudantias(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(readOnly = true)
  public Pagina<Resumen> listar(Integer idPeriodo, Estado estado, String buscar, int pagina, int tamano) {
    var filtro = new StringBuilder(AYUDANTIAS).append(Alcance.condicion());
    Map<String, Object> valores = Alcance.valores();
    if (idPeriodo != null) agregar(filtro, valores, " AND c.id_periodo = :periodo", "periodo", idPeriodo);
    if (estado != null) agregar(filtro, valores, " AND a.estado = :estado", "estado", estado.name());
    buscarEstudiante(filtro, valores, buscar);
    return pagina("a.id_ayudantia AS id, " + NOMBRE + ", s.nombre AS asignatura, k.nombre AS carrera, t.nombre AS periodo, " + DOCENTE_ACTUAL + " AS docente, a.horas_semanales, a.estado" + POR_REVISAR,
        filtro, "t.fecha_inicio DESC, s.nombre, u.apellidos, u.nombres, a.id_ayudantia", valores, pagina, tamano, Resumen.class);
  }

  /** Ganadores publicados que aún no tienen ayudantía, en períodos que no han terminado (RN-12). */
  @Transactional(readOnly = true)
  public Pagina<PorDesignar> porDesignar(String buscar, int pagina, int tamano) {
    var filtro = new StringBuilder(GANADORES);
    Map<String, Object> valores = Alcance.valores();
    buscarEstudiante(filtro, valores, buscar);
    return pagina("p.id_postulacion, " + NOMBRE + ", s.nombre AS asignatura, c.nombre AS convocatoria, " + PUNTAJE,
        filtro, "t.fecha_inicio DESC, c.id_convocatoria DESC, s.nombre, u.apellidos, u.nombres", valores, pagina, tamano, PorDesignar.class);
  }

  @Transactional(readOnly = true)
  public Propuesta propuesta(int idPostulacion) {
    return propuesta(GANADORES, Alcance.valores(), idPostulacion, null);
  }

  /** Quienes pueden ocupar el cupo que dejó una ayudantía, por orden de mérito (CU-32; RF-036). */
  @Transactional(readOnly = true)
  public Reemplazos reemplazos(int id) {
    Detalle d = obtener(id);
    if (d.estado() != Estado.FINALIZADA_ANTICIPADA && d.estado() != Estado.TERMINADA_PERDIDA) throw ReglaException.conflicto("Solo se reemplaza a quien terminó antes de tiempo.");
    record Fila(int idPostulacion, String estudiante, int posicion, BigDecimal puntaje, int idOferta, int cupos, int idEstudiante, int idPeriodo, int maximo) {}
    var filas = jdbc.sql("SELECT p.id_postulacion, u.nombres || ' ' || u.apellidos AS estudiante, (SELECT posicion FROM seleccion.resultado r WHERE r.id_postulacion = p.id_postulacion) AS posicion, " + PUNTAJE
        + ", p.id_oferta, o.cupos, p.id_estudiante, c.id_periodo, (SELECT max_ayudantias FROM normativa.version_normativa n WHERE n.id_version = c.id_version) AS maximo" + CANDIDATOS + " ORDER BY posicion")
        .params(Alcance.valores()).param("reemplaza", id).query(Fila.class).list();
    return new Reemplazos(d.estudiante(), d.asignatura(), d.convocatoria(), filas.stream()
        .map(f -> new Candidato(f.idPostulacion(), f.estudiante(), f.posicion(), f.puntaje(), impedimento(f.idOferta(), f.cupos(), f.idEstudiante(), f.idPeriodo(), f.maximo()))).toList());
  }

  @Transactional(readOnly = true)
  public Propuesta propuestaDeReemplazo(int idReemplazada, int idPostulacion) {
    record Dejada(String estudiante, LocalDate siguiente) {}
    Dejada dejada = jdbc.sql("""
        SELECT u.nombres || ' ' || u.apellidos AS estudiante, z.fecha + 1 AS siguiente FROM ayudantia.terminacion z JOIN ayudantia.ayudantia a USING (id_ayudantia)
          JOIN seleccion.postulacion p USING (id_postulacion) JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante WHERE a.id_ayudantia = :id""").param("id", idReemplazada).query(Dejada.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La ayudantía no existe o no ha terminado."));
    Map<String, Object> valores = Alcance.valores();
    valores.put("reemplaza", idReemplazada);
    Propuesta p = propuesta(CANDIDATOS, valores, idPostulacion, dejada.estudiante());
    if (!dejada.siguiente().isAfter(p.periodoDesde())) return p;
    // El día en que alguien deja el cupo todavía es suyo
    LocalDate inicio = p.fechaInicio().isBefore(dejada.siguiente()) ? dejada.siguiente() : p.fechaInicio();
    return new Propuesta(p.idPostulacion(), p.estudiante(), p.asignatura(), p.convocatoria(), p.periodo(), dejada.siguiente(), p.periodoHasta(), p.puntaje(), p.modalidades(), p.idModalidad(),
        p.horasSemanales(), p.docentes(), p.idDocente(), inicio, p.reemplazaA(), dejada.siguiente().isAfter(p.periodoHasta()) ? "El período ya termina." : p.impedimento());
  }

  private Propuesta propuesta(String entre, Map<String, Object> valores, int idPostulacion, String reemplazaA) {
    Ganador g = jdbc.sql("SELECT p.id_postulacion, p.id_oferta, p.id_estudiante, u.nombres || ' ' || u.apellidos AS estudiante, s.nombre AS asignatura, c.nombre AS convocatoria, " + PUNTAJE + """
        , t.nombre AS periodo, t.fecha_inicio AS periodo_desde, t.fecha_fin AS periodo_hasta, o.id_modalidad, o.horas_semanales, o.cupos, c.id_version, p.practica_laboral, c.id_periodo,
               (SELECT max_ayudantias FROM normativa.version_normativa n WHERE n.id_version = c.id_version) AS max_ayudantias, k.id_unidad, soporte.fn_fecha_local() AS hoy,
               (SELECT id_docente FROM academico.responsable_asignatura r WHERE r.id_asignatura = o.id_asignatura AND r.id_periodo = c.id_periodo LIMIT 1) AS id_responsable
        """ + entre + " AND p.id_postulacion = :id").params(valores).param("id", idPostulacion).query(Ganador.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado(reemplazaA == null ? "Este ganador ya fue designado o no está en tu carrera." : "Este estudiante ya no puede ocupar el cupo."));
    var modalidades = jdbc.sql("SELECT id_modalidad AS id, nombre, horas_min, horas_max FROM normativa.modalidad WHERE id_version = :version AND (:practica OR NOT practica_laboral) ORDER BY id_modalidad")
        .param("version", g.idVersion()).param("practica", g.practicaLaboral()).query(Modalidad.class).list();
    var docentes = docentes(g.idUnidad());
    Integer docente = docentes.stream().map(Persona::id).filter(d -> d.equals(g.idResponsable())).findFirst().orElse(null);
    LocalDate inicio = g.hoy().isAfter(g.periodoDesde()) ? g.hoy() : g.periodoDesde();
    return new Propuesta(g.idPostulacion(), g.estudiante(), g.asignatura(), g.convocatoria(), g.periodo(), g.periodoDesde(), g.periodoHasta(), g.puntaje(), modalidades, g.idModalidad(),
        g.horasSemanales(), docentes, docente, inicio, reemplazaA, impedimento(g.idOferta(), g.cupos(), g.idEstudiante(), g.idPeriodo(), g.maxAyudantias()));
  }

  @Transactional(readOnly = true)
  public Detalle obtener(int id) {
    Fila f = jdbc.sql("""
        SELECT a.id_ayudantia AS id, a.estado, u.nombres || ' ' || u.apellidos AS estudiante, u.correo, s.nombre AS asignatura, k.nombre AS carrera, c.nombre AS convocatoria, t.nombre AS periodo,
               t.fecha_fin AS periodo_hasta, (SELECT nombre FROM normativa.modalidad m WHERE m.id_modalidad = a.id_modalidad) AS modalidad, a.horas_semanales, a.fecha_inicio,
               (SELECT concat_ws(' ', d.titulo, d.nombres, d.apellidos) FROM seguridad.usuario d WHERE d.id_usuario = a.id_designada_por) AS designada_por, a.designada_en,
               a.id_reemplaza_a IS NULL AND p.estado <> 'GANADORA' AS resultado_corregido, k.id_unidad
        """ + AYUDANTIAS + Alcance.condicion() + " AND a.id_ayudantia = :id").params(Alcance.valores()).param("id", id).query(Fila.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La ayudantía no existe."));
    boolean coordina = Alcance.coordina();
    boolean supervisa = Alcance.supervisa();
    List<Docente> docentes = jdbc.sql("""
        SELECT x.id_docente, concat_ws(' ', d.titulo, d.nombres, d.apellidos) AS nombre, x.desde, x.hasta, CASE WHEN :supervisa THEN x.motivo_cambio END AS motivo
          FROM ayudantia.asignacion_docente x JOIN seguridad.usuario d ON d.id_usuario = x.id_docente WHERE x.id_ayudantia = :id ORDER BY x.desde""")
        .param("id", id).param("supervisa", supervisa).query(Docente.class).list();
    String actual = jdbc.sql("SELECT " + DOCENTE_ACTUAL + " FROM ayudantia.ayudantia a WHERE id_ayudantia = :id").param("id", id).query(String.class).single();
    return new Detalle(f.id(), f.estado(), f.estudiante(), f.correo(), f.asignatura(), f.carrera(), f.convocatoria(), f.periodo(), f.periodoHasta(), f.modalidad(), f.horasSemanales(), f.fechaInicio(),
        f.designadaPor(), f.designadaEn(), actual, docentes, supervisa && f.resultadoCorregido(), coordina ? cambio(f, docentes.getLast()) : null);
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
}
