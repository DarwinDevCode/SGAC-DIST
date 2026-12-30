package ec.edu.uteq.sgac.concurso.seleccion;

import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.concurso.archivos.Archivos;
import ec.edu.uteq.sgac.concurso.convocatorias.ConsultaConvocatorias.EstadoOferta;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Citacion;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Declarados;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Estado;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Componente;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Modo;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lo que ve la comisión: las convocatorias que integra, sus asignaturas y sus postulantes admitidos (CU-24 a CU-27; RF-020). */
@Service
public class ConsultaSeleccion {
  static final ZoneId ZONA = ZoneId.of("America/Guayaquil");
  private static final DateTimeFormatter MOMENTO = DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm");
  /** Estados de quienes llegaron al concurso. */
  static final String EN_CONCURSO = "p.estado IN ('ADMITIDA', 'CALIFICADA', 'NO_SE_PRESENTO', 'GANADORA', 'NO_GANADORA', 'DESIERTA')";
  /** Solo quien integra hoy la comisión; usa el parámetro «usuario». */
  static final String INTEGRA = "EXISTS (SELECT 1 FROM seleccion.integrante_comision i WHERE i.id_convocatoria = c.id_convocatoria AND i.id_usuario = :usuario AND i.hasta IS NULL)";

  /** Un reemplazo ocupa el mismo cargo que la persona a quien reemplaza; usa el parámetro «integrante». */
  static final String MISMO_CARGO = "seleccion.fn_puesto(id_integrante) = seleccion.fn_puesto(:integrante)";

  @Schema(name = "ConvocatoriaPorCalificar")
  public record Convocatoria(int id, String nombre, String carrera, List<Asignatura> asignaturas) {}

  @Schema(name = "AsignaturaPorCalificar")
  public record Asignatura(int idOferta, String nombre, int cupos, EstadoOferta estado, int postulantes) {}

  /**
   * @param faltantes por qué la comisión no puede calificar; vacía si está completa
   * @param diasCitacion anticipación mínima de la citación
   * @param minutosPorPostulante exposición y preguntas
   */
  @Schema(name = "ConcursoDeAsignatura")
  public record Oferta(int id, int idConvocatoria, String convocatoria, String asignatura, int cupos, EstadoOferta estado, LocalDate inscripcionHasta, boolean inscripcionCerrada,
      BigDecimal puntajeMinimo, int diasCitacion, int minutosPorPostulante, List<Componente> componentes, List<String> faltantes) {}

  /** @param orden de inscripción */
  @Schema(name = "PostulacionPorCalificar")
  public record Resumen(int id, int orden, String estudiante, Estado estado, List<Puntaje> puntajes, @Schema(nullable = true) Citacion citacion) {}

  /**
   * @param puntaje de lo calificado hasta ahora; nulo si nadie ha calificado
   * @param completo ya calificaron todos los que deben hacerlo
   */
  @Schema(name = "PuntajeDeComponente")
  public record Puntaje(int idComponente, @Schema(nullable = true) BigDecimal puntaje, boolean completo) {}

  @Schema(name = "EvaluacionDePostulacion")
  public record Evaluacion(int id, int idOferta, String estudiante, String asignatura, String convocatoria, Estado estado, Declarados declarados, List<Documento> documentos,
      @Schema(nullable = true) Citacion citacion, List<EvaluacionDeComponente> componentes, @Schema(nullable = true) String impideInasistencia, boolean resultadosPublicados,
      List<Correccion> correcciones) {}

  /** @param detalle el rubro corregido o «Orden de mérito» */
  @Schema(name = "CorreccionRegistrada")
  public record Correccion(OffsetDateTime corregidaEn, String autor, String detalle, String valorAnterior, String valorNuevo, String motivo, @Schema(nullable = true) String resolucion) {}

  @Schema(name = "DocumentoDelPostulante")
  public record Documento(int id, String tipo, String nombre, long tamano) {}

  /**
   * @param impedimento por qué quien consulta no puede calificarlo ahora
   * @param corregible la asignatura ya se cerró y quien consulta puede corregir esta calificación con un motivo (RN-27)
   */
  @Schema(name = "EvaluacionDeComponente")
  public record EvaluacionDeComponente(Componente componente, Puntaje puntaje, List<Calificacion> calificaciones, @Schema(nullable = true) String impedimento, boolean corregible) {}

  /** @param propia de quien consulta o de la persona a quien reemplazó */
  @Schema(name = "CalificacionRegistrada")
  public record Calificacion(String integrante, String cargo, OffsetDateTime registradaEn, BigDecimal puntaje, boolean propia, List<RubroCalificado> rubros) {}

  @Schema(name = "PuntosDeRubro")
  public record RubroCalificado(int idRubro, BigDecimal puntos, List<Dato> datos) {}

  /** @param idDocumento el que lo respalda, de los que presentó el postulante */
  @Schema(name = "DatoDeCalificacion")
  public record Dato(@Schema(nullable = true) String descripcion, BigDecimal valor, @Schema(nullable = true) Integer idDocumento) {}

  /** Una postulación con lo necesario para decidir si se puede calificar. */
  record Situacion(int id, Estado estado, int idOferta, EstadoOferta estadoOferta, int idConvocatoria, int idVersion, int idIntegrante) {}

  private final JdbcClient jdbc;
  private final Modelo modelo;
  private final Archivos archivos;

  ConsultaSeleccion(JdbcClient jdbc, Modelo modelo, Archivos archivos) {
    this.jdbc = jdbc;
    this.modelo = modelo;
    this.archivos = archivos;
  }

  @Transactional(readOnly = true)
  public List<Convocatoria> convocatorias() {
    record Fila(int id, String convocatoria, String carrera, int idOferta, String nombre, int cupos, EstadoOferta estado, int postulantes) {}
    Map<Integer, Convocatoria> porId = new LinkedHashMap<>();
    jdbc.sql("SELECT c.id_convocatoria AS id, c.nombre AS convocatoria, k.nombre AS carrera, o.id_oferta, a.nombre, o.cupos, o.estado, (SELECT count(*) FROM seleccion.postulacion p WHERE p.id_oferta = o.id_oferta AND "
        + EN_CONCURSO + ") AS postulantes FROM seleccion.convocatoria c JOIN academico.carrera k USING (id_carrera) JOIN seleccion.oferta o USING (id_convocatoria) JOIN academico.asignatura a USING (id_asignatura) WHERE "
        + INTEGRA + " AND o.estado <> 'RETIRADA' ORDER BY c.inscripcion_desde DESC, c.id_convocatoria DESC, a.nombre").param("usuario", usuario()).query(Fila.class).list()
        .forEach(f -> porId.computeIfAbsent(f.id(), id -> new Convocatoria(id, f.convocatoria(), f.carrera(), new ArrayList<>())).asignaturas()
            .add(new Asignatura(f.idOferta(), f.nombre(), f.cupos(), f.estado(), f.postulantes())));
    return List.copyOf(porId.values());
  }

  /** Comprueba que la persona integre hoy la comisión. */
  @Transactional(readOnly = true)
  public void integra(int idConvocatoria) {
    if (jdbc.sql("SELECT 1 FROM seleccion.convocatoria c WHERE c.id_convocatoria = :id AND " + INTEGRA).param("id", idConvocatoria).param("usuario", usuario()).query(Integer.class).optional().isEmpty()) {
      throw ReglaException.noEncontrado("La convocatoria no existe o no integras su comisión.");
    }
  }

  @Transactional(readOnly = true)
  public Oferta oferta(int id) {
    return oferta(id, INTEGRA).orElseThrow(() -> ReglaException.noEncontrado("La asignatura no existe o no integras su comisión."));
  }

  /** Para quien ya comprobó por otra vía que puede verla. */
  Oferta ofertaSinComprobar(int id) {
    return oferta(id, "true").orElseThrow();
  }

  private Optional<Oferta> oferta(int id, String condicion) {
    return jdbc.sql("""
        SELECT o.id_oferta, c.id_convocatoria, c.nombre, a.nombre, o.cupos, o.estado, c.inscripcion_hasta, soporte.fn_fecha_local() > c.inscripcion_hasta, n.puntaje_minimo, n.dias_citacion,
               n.minutos_exposicion + n.minutos_preguntas, n.id_version
          FROM seleccion.oferta o JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN academico.asignatura a USING (id_asignatura) JOIN normativa.version_normativa n USING (id_version)
         WHERE o.id_oferta = :id AND\s""" + condicion).param("id", id).param("usuario", usuario())
        .query((f, i) -> new Oferta(f.getInt(1), f.getInt(2), f.getString(3), f.getString(4), f.getInt(5), EstadoOferta.valueOf(f.getString(6)), f.getObject(7, LocalDate.class), f.getBoolean(8),
            f.getBigDecimal(9), f.getInt(10), f.getInt(11), modelo.deVersion(f.getInt(12)), faltantes(f.getInt(2)))).optional();
  }

  /** En orden de inscripción, que es el de la oposición (RN-07). */
  @Transactional(readOnly = true)
  public Pagina<Resumen> postulaciones(int idOferta, int pagina, int tamano) {
    Oferta o = oferta(idOferta);
    int numero = Math.max(0, pagina);
    int filas = Pagina.tamanoValido(tamano);
    record Fila(int id, int orden, String estudiante, Estado estado, String tema, OffsetDateTime fechaHora, String lugar) {}
    long total = jdbc.sql("SELECT count(*) FROM seleccion.postulacion p WHERE p.id_oferta = :id AND " + EN_CONCURSO).param("id", idOferta).query(Long.class).single();
    List<Fila> pagina1 = jdbc.sql("""
        SELECT p.id_postulacion AS id, row_number() OVER (ORDER BY p.enviada_en, p.id_postulacion) AS orden, u.apellidos || ' ' || u.nombres AS estudiante, p.estado, x.tema, x.fecha_hora, x.lugar
          FROM seleccion.postulacion p JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante LEFT JOIN seleccion.oposicion x USING (id_postulacion)
         WHERE p.id_oferta = :id AND\s""" + EN_CONCURSO + " ORDER BY orden LIMIT :filas OFFSET :desde").param("id", idOferta).param("filas", filas).param("desde", (long) numero * filas).query(Fila.class).list();
    Map<Integer, Map<Integer, Puntaje>> puntajes = puntajes(pagina1.stream().map(Fila::id).toList());
    return new Pagina<>(pagina1.stream().map(f -> new Resumen(f.id(), f.orden(), f.estudiante(), f.estado(),
        o.componentes().stream().map(c -> puntaje(puntajes, f.id(), c.id())).toList(), f.tema() == null ? null : new Citacion(f.tema(), f.fechaHora(), f.lugar()))).toList(), numero, filas, total);
  }

  @Transactional(readOnly = true)
  public Evaluacion evaluacion(int id) {
    Situacion s = situacion(id, false);
    record Fila(String estudiante, String asignatura, String convocatoria, String carrera, int semestre, BigDecimal porcentajeMalla, BigDecimal calificacion, BigDecimal horasDisponibles,
        boolean practicaLaboral) {}
    Fila f = jdbc.sql("""
        SELECT u.nombres || ' ' || u.apellidos AS estudiante, a.nombre AS asignatura, c.nombre AS convocatoria, k.nombre AS carrera, p.semestre, p.porcentaje_malla,
               p.calificacion_asignatura AS calificacion, p.horas_disponibles, p.practica_laboral
          FROM seleccion.postulacion p JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
          JOIN academico.asignatura a USING (id_asignatura) JOIN academico.carrera k ON k.id_carrera = p.id_carrera WHERE p.id_postulacion = :id""").param("id", id).query(Fila.class).single();
    var documentos = jdbc.sql("""
        SELECT d.id_documento AS id, t.nombre AS tipo, a.nombre_original AS nombre, a.tamano_bytes AS tamano FROM seleccion.documento_postulacion d
          JOIN normativa.tipo_documento t USING (id_tipo_documento) JOIN soporte.archivo a USING (id_archivo) WHERE d.id_postulacion = :id AND d.vigente ORDER BY t.orden, t.nombre""")
        .param("id", id).query(Documento.class).list();
    Citacion citacion = citacion(id);
    Map<Integer, List<Calificacion>> calificaciones = calificaciones(id, s.idIntegrante());
    var puntajes = puntajes(List.of(id));
    var componentes = modelo.deVersion(s.idVersion()).stream()
        .map(c -> new EvaluacionDeComponente(c, puntaje(puntajes, id, c.id()), calificaciones.getOrDefault(c.id(), List.of()), impedimento(s, c, citacion),
            cerrada(s) && calificaciones.getOrDefault(c.id(), List.of()).stream().anyMatch(x -> x.propia() || c.modo() == Modo.UNICA))).toList();
    return new Evaluacion(id, s.idOferta(), f.estudiante(), f.asignatura(), f.convocatoria(), s.estado(),
        new Declarados(f.carrera(), f.semestre(), f.porcentajeMalla(), f.calificacion(), f.horasDisponibles(), f.practicaLaboral()), documentos, citacion, componentes,
        impideInasistencia(s, citacion), publicados(s.idConvocatoria()), correcciones(id));
  }

  /** Las registradas en una postulación, de la más reciente a la más antigua. */
  public List<Correccion> correcciones(int id) {
    return jdbc.sql("""
        SELECT x.corregida_en, concat_ws(' ', u.titulo, u.nombres, u.apellidos) AS autor, x.detalle, x.valor_anterior, x.valor_nuevo, x.motivo, r.organo || ' ' || r.numero AS resolucion
          FROM seleccion.correccion x JOIN seguridad.usuario u ON u.id_usuario = x.id_autor LEFT JOIN soporte.resolucion r USING (id_resolucion)
         WHERE x.id_postulacion = :id ORDER BY x.id_correccion DESC""").param("id", id).query(Correccion.class).list();
  }

  boolean publicados(int idConvocatoria) {
    return jdbc.sql("SELECT estado = 'RESULTADOS_PUBLICADOS' FROM seleccion.convocatoria WHERE id_convocatoria = :id").param("id", idConvocatoria).query(Boolean.class).single();
  }

  /** Ya tiene un lugar en el orden de mérito. */
  static boolean cerrada(Situacion s) {
    return s.estado() == Estado.GANADORA || s.estado() == Estado.NO_GANADORA || s.estado() == Estado.DESIERTA;
  }

  @Transactional(readOnly = true)
  public Archivos.Contenido documento(int id, int idDocumento) {
    situacion(id, false);
    return archivos.leer(jdbc.sql("SELECT id_archivo FROM seleccion.documento_postulacion WHERE id_postulacion = :id AND id_documento = :documento")
        .param("id", id).param("documento", idDocumento).query(Integer.class).optional().orElseThrow(ConsultaSeleccion::noExiste));
  }

  // --- Reglas que comparten la lectura y el registro ---

  /** @param bloquear impide que se cierre la asignatura o cambie la postulación mientras se califica */
  Situacion situacion(int id, boolean bloquear) {
    return jdbc.sql("""
        SELECT p.id_postulacion AS id, p.estado, o.id_oferta, o.estado AS estado_oferta, c.id_convocatoria, c.id_version, i.id_integrante
          FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
          JOIN seleccion.integrante_comision i ON i.id_convocatoria = c.id_convocatoria AND i.id_usuario = :usuario AND i.hasta IS NULL
         WHERE p.id_postulacion = :id AND\s""" + EN_CONCURSO + (bloquear ? " FOR UPDATE OF p" : "")).param("id", id).param("usuario", usuario()).query(Situacion.class).optional()
        .orElseThrow(ConsultaSeleccion::noExiste);
  }

  /** Por qué no se puede calificar el componente ahora; nulo si se puede. */
  String impedimento(Situacion s, Componente c, Citacion citacion) {
    if (!faltantes(s.idConvocatoria()).isEmpty()) return "La comisión todavía no está completa.";
    if (s.estadoOferta() != EstadoOferta.ACTIVA) return "La calificación de esta asignatura ya se cerró.";
    if (s.estado() == Estado.NO_SE_PRESENTO) return "No se presentó a la oposición.";
    if (s.estado() != Estado.ADMITIDA) return "La postulación ya no se califica.";
    if (c.modo() == Modo.UNICA) return null;
    String pendiente = pruebaPendiente(citacion);
    if (pendiente != null) return pendiente;
    // Quien reemplaza a otro no vuelve a calificar lo que ese puesto ya calificó (RF-060)
    return jdbc.sql("""
        SELECT 'Ya la calificó ' || concat_ws(' ', u.titulo, u.nombres, u.apellidos) || ', a quien reemplazas.' FROM seleccion.calificacion x JOIN normativa.rubro r USING (id_rubro)
          JOIN seleccion.integrante_comision i USING (id_integrante) JOIN seguridad.usuario u USING (id_usuario)
         WHERE x.id_postulacion = :id AND r.id_componente = :componente AND x.id_integrante <> :integrante AND seleccion.fn_puesto(x.id_integrante) = seleccion.fn_puesto(:integrante) LIMIT 1""")
        .param("id", s.id()).param("componente", c.id()).param("integrante", s.idIntegrante()).query(String.class).optional().orElse(null);
  }

  String impideInasistencia(Situacion s, Citacion citacion) {
    if (s.estadoOferta() != EstadoOferta.ACTIVA || s.estado() != Estado.ADMITIDA) return "La postulación ya no admite cambios.";
    String pendiente = pruebaPendiente(citacion);
    if (pendiente != null) return pendiente;
    boolean calificada = jdbc.sql("""
        SELECT EXISTS (SELECT 1 FROM seleccion.calificacion JOIN normativa.rubro USING (id_rubro) JOIN normativa.componente_evaluacion USING (id_componente)
                        WHERE id_postulacion = :id AND modo_calificacion = 'PROMEDIO')""").param("id", s.id()).query(Boolean.class).single();
    return calificada ? "Un integrante ya calificó su oposición." : null;
  }

  private static String pruebaPendiente(Citacion c) {
    if (c == null) return "Todavía no tiene fecha de oposición.";
    return c.fechaHora().isAfter(OffsetDateTime.now()) ? "La oposición es el " + MOMENTO.format(c.fechaHora().atZoneSameInstant(ZONA)) + "." : null;
  }

  Citacion citacion(int id) {
    return jdbc.sql("SELECT tema, fecha_hora, lugar FROM seleccion.oposicion WHERE id_postulacion = :id").param("id", id).query(Citacion.class).optional().orElse(null);
  }

  List<String> faltantes(int idConvocatoria) {
    return jdbc.sql("SELECT regexp_replace(e, '^[A-Z]+-[0-9]+: ', '') FROM seleccion.fn_errores_comision(:id) e").param("id", idConvocatoria).query(String.class).list();
  }

  private Map<Integer, List<Calificacion>> calificaciones(int id, int integrante) {
    record FilaDato(int idCalificacion, String descripcion, BigDecimal valor, Integer idDocumento) {}
    record Fila(int idCalificacion, int idComponente, int idIntegrante, boolean propia, String integrante, String cargo, OffsetDateTime registradaEn, int idRubro, BigDecimal puntos) {}
    Map<Integer, List<Dato>> datos = jdbc.sql("""
        SELECT d.id_calificacion, d.descripcion, d.valor, d.id_documento FROM seleccion.dato_calificacion d JOIN seleccion.calificacion x USING (id_calificacion)
         WHERE x.id_postulacion = :id ORDER BY d.id_calificacion, d.orden""").param("id", id).query(FilaDato.class).stream()
        .collect(Collectors.groupingBy(FilaDato::idCalificacion, Collectors.mapping(d -> new Dato(d.descripcion(), d.valor(), d.idDocumento()), Collectors.toList())));
    Map<Integer, Map<Integer, List<Fila>>> filas = jdbc.sql("""
        SELECT x.id_calificacion, r.id_componente, x.id_integrante, seleccion.fn_puesto(x.id_integrante) = seleccion.fn_puesto(:integrante) AS propia, concat_ws(' ', u.titulo, u.nombres, u.apellidos) AS integrante, k.nombre AS cargo,
               x.registrada_en, x.id_rubro, x.puntos
          FROM seleccion.calificacion x JOIN normativa.rubro r USING (id_rubro) JOIN seleccion.integrante_comision i USING (id_integrante) JOIN seguridad.usuario u USING (id_usuario)
          JOIN normativa.cargo_comision k USING (id_cargo) WHERE x.id_postulacion = :id ORDER BY k.id_cargo, x.id_integrante, r.literal""").param("id", id).param("integrante", integrante).query(Fila.class).stream()
        .collect(Collectors.groupingBy(Fila::idComponente, Collectors.groupingBy(Fila::idIntegrante, LinkedHashMap::new, Collectors.toList())));
    Map<Integer, List<Calificacion>> resultado = new LinkedHashMap<>();
    filas.forEach((componente, porIntegrante) -> resultado.put(componente, porIntegrante.values().stream().map(g -> {
      Fila f = g.getFirst();
      return new Calificacion(f.integrante(), f.cargo(), g.stream().map(Fila::registradaEn).max(OffsetDateTime::compareTo).orElseThrow(),
          g.stream().map(Fila::puntos).reduce(BigDecimal.ZERO, BigDecimal::add), f.propia(),
          g.stream().map(x -> new RubroCalificado(x.idRubro(), x.puntos(), datos.getOrDefault(x.idCalificacion(), List.of()))).toList());
    }).toList()));
    return resultado;
  }

  /** De cada postulación, por componente. */
  Map<Integer, Map<Integer, Puntaje>> puntajes(List<Integer> postulaciones) {
    if (postulaciones.isEmpty()) return Map.of();
    record Fila(int idPostulacion, int idComponente, BigDecimal puntaje, boolean completa) {}
    return jdbc.sql("SELECT id_postulacion, id_componente, puntaje, completa FROM seleccion.v_puntaje_componente WHERE id_postulacion IN (:ids)").param("ids", postulaciones).query(Fila.class).stream()
        .collect(Collectors.groupingBy(Fila::idPostulacion, Collectors.toMap(Fila::idComponente, f -> new Puntaje(f.idComponente(), f.puntaje(), f.completa()))));
  }

  static Puntaje puntaje(Map<Integer, Map<Integer, Puntaje>> puntajes, int postulacion, int componente) {
    return puntajes.getOrDefault(postulacion, Map.of()).getOrDefault(componente, new Puntaje(componente, null, false));
  }

  static int usuario() {
    return UsuarioActual.obligatorio().id();
  }

  /** Lo que la persona no puede ver se informa igual que lo que no existe. */
  static ReglaException noExiste() {
    return ReglaException.noEncontrado("La postulación no existe o no integras su comisión.");
  }
}
