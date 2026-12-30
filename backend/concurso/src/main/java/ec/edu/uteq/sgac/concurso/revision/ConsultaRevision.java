package ec.edu.uteq.sgac.concurso.revision;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.Roles;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.concurso.archivos.Archivos;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Declarados;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Estado;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.EstadoDocumento;
import ec.edu.uteq.sgac.concurso.seleccion.ConsultaSeleccion;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Postulaciones que revisa quien ingresó: el coordinador, las de su carrera; el docente, las de sus asignaturas (RNF-019). */
@Service
public class ConsultaRevision {

  /** Lo que falta hacer con una postulación enviada. */
  @Schema(name = "TareaDeRevision", enumAsRef = true)
  public enum Tarea { DOCUMENTOS, AVAL, ADMISION }

  @Schema(name = "PostulacionPorRevisar")
  public record Resumen(int id, String estudiante, String asignatura, String convocatoria, Estado estado, OffsetDateTime enviadaEn, int documentosPorRevisar, int documentosObservados,
      @Schema(nullable = true) Boolean avalFavorable) {}

  @Schema(name = "ConvocatoriaPorRevisar")
  public record Convocatoria(int id, String nombre, List<Asignatura> asignaturas) {}

  @Schema(name = "AsignaturaPorRevisar")
  public record Asignatura(int idOferta, String nombre) {}

  @Schema(name = "ResultadoDeRequisito", enumAsRef = true)
  public enum Resultado { CUMPLE, NO_CUMPLE }

  /**
   * Los datos académicos son declarados: nadie los ha comprobado en el SGA (RN-19).
   *
   * @param requisitos solo para el coordinador, que es quien los verifica
   * @param faltaParaAdmitir por qué todavía no se puede admitir; solo para el coordinador y mientras esté en revisión
   * @param correccion lo que el coordinador puede corregir después de decidir la admisión (RF-061); nulo si no procede
   */
  @Schema(name = "RevisionDePostulacion")
  public record Detalle(int id, Estado estado, @Schema(nullable = true) String motivoEstado, OffsetDateTime enviadaEn, String estudiante, String correo, String convocatoria,
      LocalDate inscripcionHasta, String asignatura, @Schema(nullable = true) String docente, Declarados declarados, List<Documento> documentos,
      @Schema(nullable = true) Aval aval, List<Requisito> requisitos, List<String> faltaParaAdmitir,
      @Schema(nullable = true) Correccion correccion, List<ConsultaSeleccion.Correccion> correcciones) {}

  /**
   * @param admision también puede cambiar el resultado de la admisión, no solo la verificación
   * @param enOrdenDeMerito la asignatura ya se cerró y tiene un puesto
   * @param resultadosPublicados hace falta la resolución que lo autoriza (RN-27)
   */
  @Schema(name = "CorreccionPosible")
  public record Correccion(boolean admision, boolean enOrdenDeMerito, boolean resultadosPublicados) {}

  /**
   * @param aplica falso si solo se exige para la práctica laboral y no es el caso
   * @param esAval lo cumple el aval favorable del docente
   * @param documentos los que lo respaldan según el reglamento
   */
  @Schema(name = "RequisitoPorVerificar")
  public record Requisito(int id, String literal, String descripcion, boolean obligatorio, boolean aplica, boolean esAval, List<String> documentos,
      @Schema(nullable = true) Resultado resultado, @Schema(nullable = true) String observacion, @Schema(nullable = true) Integer idDocumento,
      @Schema(nullable = true) String verificador, @Schema(nullable = true) OffsetDateTime verificadoEn) {}

  @Schema(name = "AvalDelDocente")
  public record Aval(boolean favorable, @Schema(nullable = true) String observacion, String docente, OffsetDateTime registradoEn) {}

  @Schema(name = "DocumentoPorRevisar")
  public record Documento(int id, String tipo, String nombre, long tamano, EstadoDocumento estado, @Schema(nullable = true) String observacion,
      @Schema(nullable = true) String revisor, @Schema(nullable = true) OffsetDateTime revisadoEn) {}

  private record Fila(int id, Estado estado, String motivoEstado, OffsetDateTime enviadaEn, String estudiante, String correo, String convocatoria, LocalDate inscripcionHasta,
      String asignatura, String docente, String carrera, int semestre, BigDecimal porcentajeMalla, BigDecimal calificacion, BigDecimal horasDisponibles, boolean practicaLaboral, boolean cerrada,
      boolean publicada) {}

  private static final String ORIGEN = """
       FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
       JOIN academico.asignatura a USING (id_asignatura) JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante
      WHERE\s""";

  private final JdbcClient jdbc;
  private final Archivos archivos;
  private final ConsultaSeleccion seleccion;

  ConsultaRevision(JdbcClient jdbc, Archivos archivos, ConsultaSeleccion seleccion) {
    this.jdbc = jdbc;
    this.archivos = archivos;
    this.seleccion = seleccion;
  }

  /** Primero la convocatoria más reciente y, en ella, en el orden en que se enviaron. */
  @Transactional(readOnly = true)
  public Pagina<Resumen> listar(Integer idConvocatoria, Integer idOferta, Estado estado, Tarea tarea, String buscar, int pagina, int tamano) {
    var filtro = new StringBuilder(ORIGEN).append(alcance());
    Map<String, Object> valores = new LinkedHashMap<>(Map.of("ambito", ambito()));
    if (idConvocatoria != null) agregar(filtro, valores, " AND c.id_convocatoria = :convocatoria", "convocatoria", idConvocatoria);
    if (idOferta != null) agregar(filtro, valores, " AND o.id_oferta = :oferta", "oferta", idOferta);
    if (estado != null) agregar(filtro, valores, " AND p.estado = :estado", "estado", estado.name());
    if (buscar != null && !buscar.isBlank()) {
      agregar(filtro, valores, " AND strpos(lower(concat_ws(' ', u.apellidos, u.nombres, u.apellidos)), lower(:buscar)) > 0", "buscar", buscar.strip());
    }
    if (tarea != null) filtro.append(" AND p.estado = 'ENVIADA' AND ").append(condicion(tarea));
    int numero = Math.max(0, pagina);
    int filas = Pagina.tamanoValido(tamano);
    long total = jdbc.sql("SELECT count(*)" + filtro).params(valores).query(Long.class).single();
    var contenido = jdbc.sql("""
        SELECT p.id_postulacion AS id, u.apellidos || ' ' || u.nombres AS estudiante, a.nombre AS asignatura, c.nombre AS convocatoria, p.estado, p.enviada_en,
               (SELECT count(*) FROM seleccion.documento_postulacion d WHERE d.id_postulacion = p.id_postulacion AND d.vigente AND d.estado = 'PENDIENTE') AS documentos_por_revisar,
               (SELECT count(*) FROM seleccion.documento_postulacion d WHERE d.id_postulacion = p.id_postulacion AND d.vigente AND d.estado = 'OBSERVADO') AS documentos_observados,
               (SELECT v.favorable FROM seleccion.aval_docente v WHERE v.id_postulacion = p.id_postulacion) AS aval_favorable
        """ + filtro + " ORDER BY c.inscripcion_desde DESC, c.id_convocatoria DESC, p.enviada_en, p.id_postulacion LIMIT :filas OFFSET :desde")
        .params(valores).param("filas", filas).param("desde", (long) numero * filas).query(Resumen.class).list();
    return new Pagina<>(contenido, numero, filas, total);
  }

  /** Convocatorias y asignaturas con postulaciones a su cargo, para filtrar la lista. */
  @Transactional(readOnly = true)
  public List<Convocatoria> convocatorias() {
    record Ofertada(int idConvocatoria, String convocatoria, int idOferta, String asignatura) {}
    Map<Integer, Convocatoria> porId = new LinkedHashMap<>();
    jdbc.sql("SELECT DISTINCT c.inscripcion_desde, c.id_convocatoria, c.nombre AS convocatoria, o.id_oferta, a.nombre AS asignatura" + ORIGEN + alcance()
        + " ORDER BY c.inscripcion_desde DESC, c.id_convocatoria DESC, a.nombre").param("ambito", ambito()).query(Ofertada.class).list()
        .forEach(o -> porId.computeIfAbsent(o.idConvocatoria(), id -> new Convocatoria(id, o.convocatoria(), new ArrayList<>())).asignaturas().add(new Asignatura(o.idOferta(), o.asignatura())));
    return List.copyOf(porId.values());
  }

  @Transactional(readOnly = true)
  public Detalle obtener(int id) {
    Fila f = jdbc.sql("""
        SELECT p.id_postulacion AS id, p.estado, p.motivo_estado, p.enviada_en, u.nombres || ' ' || u.apellidos AS estudiante, u.correo, c.nombre AS convocatoria,
               c.inscripcion_hasta, a.nombre AS asignatura,
               (SELECT concat_ws(' ', d.titulo, d.nombres, d.apellidos) FROM academico.responsable_asignatura r JOIN seguridad.usuario d ON d.id_usuario = r.id_docente
                 WHERE r.id_asignatura = o.id_asignatura AND r.id_periodo = c.id_periodo LIMIT 1) AS docente,
               (SELECT nombre FROM academico.carrera k WHERE k.id_carrera = p.id_carrera) AS carrera, p.semestre, p.porcentaje_malla, p.calificacion_asignatura AS calificacion,
               p.horas_disponibles, p.practica_laboral, o.estado <> 'ACTIVA' AS cerrada, c.estado = 'RESULTADOS_PUBLICADOS' AS publicada
        """ + ORIGEN + alcance() + " AND p.id_postulacion = :id").param("ambito", ambito()).param("id", id).query(Fila.class).optional().orElseThrow(ConsultaRevision::noExiste);
    var documentos = jdbc.sql("""
        SELECT d.id_documento AS id, t.nombre AS tipo, f.nombre_original AS nombre, f.tamano_bytes AS tamano, d.estado, d.observacion,
               nullif(concat_ws(' ', v.titulo, v.nombres, v.apellidos), '') AS revisor, d.revisado_en
          FROM seleccion.documento_postulacion d JOIN normativa.tipo_documento t USING (id_tipo_documento) JOIN soporte.archivo f USING (id_archivo)
          LEFT JOIN seguridad.usuario v ON v.id_usuario = d.id_revisor
         WHERE d.id_postulacion = :id AND d.vigente ORDER BY t.orden, t.nombre""").param("id", id).query(Documento.class).list();
    var aval = jdbc.sql("""
        SELECT v.favorable, v.observacion, concat_ws(' ', u.titulo, u.nombres, u.apellidos) AS docente, v.registrado_en
          FROM seleccion.aval_docente v JOIN seguridad.usuario u ON u.id_usuario = v.id_docente WHERE v.id_postulacion = :id""")
        .param("id", id).query(Aval.class).optional().orElse(null);
    boolean coordina = UsuarioActual.obligatorio().rol().equals(Roles.COORDINADOR);
    return new Detalle(f.id(), f.estado(), f.motivoEstado(), f.enviadaEn(), f.estudiante(), f.correo(), f.convocatoria(), f.inscripcionHasta(), f.asignatura(), f.docente(),
        new Declarados(f.carrera(), f.semestre(), f.porcentajeMalla(), f.calificacion(), f.horasDisponibles(), f.practicaLaboral()), documentos, aval, coordina ? requisitos(id) : List.of(),
        coordina && f.estado() == Estado.ENVIADA ? faltaParaAdmitir(id) : List.of(), coordina ? correccion(f.estado(), f.cerrada(), f.publicada()) : null,
        coordina ? seleccion.correcciones(id) : List.of());
  }

  /**
   * Quien no se presentó ya está fuera del concurso, y a quien no fue admitido no se le puede incluir en una asignatura ya cerrada: en
   * esos casos solo se corrige la verificación.
   */
  static Correccion correccion(Estado estado, boolean cerrada, boolean publicada) {
    return switch (estado) {
      case ENVIADA, DESISTIDA, ANULADA, CALIFICADA -> null;
      case ADMITIDA -> new Correccion(true, false, publicada);
      case NO_ADMITIDA -> new Correccion(!cerrada, false, publicada);
      case NO_SE_PRESENTO -> new Correccion(false, false, publicada);
      case GANADORA, NO_GANADORA, DESIERTA -> new Correccion(true, true, publicada);
    };
  }

  /** Lo que impide admitirla. La regla está en la base, que la vuelve a comprobar al guardar (RF-015, RF-016). */
  List<String> faltaParaAdmitir(int id) {
    var falta = new ArrayList<>(incumplidos(id));
    boolean sinRevisar = jdbc.sql("SELECT " + condicion(Tarea.DOCUMENTOS) + " FROM seleccion.postulacion p WHERE p.id_postulacion = :id").param("id", id).query(Boolean.class).single();
    if (sinRevisar) falta.addFirst("hay documentos sin revisar");
    return mayusculas(falta);
  }

  List<String> incumplidos(int id) {
    return jdbc.sql("SELECT regexp_replace(e, '^[A-Z]+-[0-9]+: ', '') FROM seleccion.fn_errores_admision(:id) e").param("id", id).query(String.class).list();
  }

  static List<String> mayusculas(List<String> textos) {
    return textos.stream().map(t -> Character.toUpperCase(t.charAt(0)) + t.substring(1)).toList();
  }

  List<Requisito> requisitos(int id) {
    return jdbc.sql("""
        SELECT r.id_requisito, r.literal, r.descripcion, r.obligatorio, r.condicion = 'SIEMPRE' OR p.practica_laboral, r.responsable = 'DOCENTE',
               ARRAY(SELECT t.nombre FROM normativa.requisito_documento x JOIN normativa.tipo_documento t USING (id_tipo_documento) WHERE x.id_requisito = r.id_requisito ORDER BY t.orden),
               v.resultado, v.observacion, v.id_documento, concat_ws(' ', u.titulo, u.nombres, u.apellidos), v.verificado_en
          FROM seleccion.postulacion p JOIN normativa.requisito r ON r.id_version = seleccion.fn_version_postulacion(p.id_postulacion)
          LEFT JOIN seleccion.verificacion_requisito v ON v.id_postulacion = p.id_postulacion AND v.id_requisito = r.id_requisito
          LEFT JOIN seguridad.usuario u ON u.id_usuario = v.id_verificador
         WHERE p.id_postulacion = :id ORDER BY r.literal""").param("id", id)
        .query((f, i) -> {
          String resultado = f.getString(8);
          return new Requisito(f.getInt(1), f.getString(2), f.getString(3), f.getBoolean(4), f.getBoolean(5), f.getBoolean(6), List.of((String[]) f.getArray(7).getArray()),
              resultado == null ? null : Resultado.valueOf(resultado), f.getString(9), f.getObject(10, Integer.class), resultado == null ? null : f.getString(11),
              f.getObject(12, OffsetDateTime.class));
        }).list();
  }

  @Transactional(readOnly = true)
  public Archivos.Contenido documento(int id, int idDocumento) {
    return archivos.leer(jdbc.sql("SELECT (SELECT d.id_archivo FROM seleccion.documento_postulacion d WHERE d.id_postulacion = p.id_postulacion AND d.id_documento = :documento)"
        + ORIGEN + alcance() + " AND p.id_postulacion = :id")
        .param("ambito", ambito()).param("id", id).param("documento", idDocumento).query(Integer.class).optional().orElseThrow(ConsultaRevision::noExiste));
  }

  private static String condicion(Tarea t) {
    return switch (t) {
      case DOCUMENTOS -> "EXISTS (SELECT 1 FROM seleccion.documento_postulacion d WHERE d.id_postulacion = p.id_postulacion AND d.vigente AND d.estado = 'PENDIENTE')";
      case AVAL -> "NOT EXISTS (SELECT 1 FROM seleccion.aval_docente v WHERE v.id_postulacion = p.id_postulacion)";
      case ADMISION -> "NOT " + condicion(Tarea.DOCUMENTOS) + " AND NOT " + condicion(Tarea.AVAL);
    };
  }

  private static void agregar(StringBuilder filtro, Map<String, Object> valores, String condicion, String nombre, Object valor) {
    filtro.append(condicion);
    valores.put(nombre, valor);
  }

  /** Lo que cada rol tiene a su cargo; usa el parámetro «ambito». */
  static String alcance() {
    return switch (UsuarioActual.obligatorio().rol()) {
      case Roles.COORDINADOR -> "c.id_carrera = :ambito";
      case Roles.DOCENTE -> "EXISTS (SELECT 1 FROM academico.responsable_asignatura r WHERE r.id_asignatura = o.id_asignatura AND r.id_periodo = c.id_periodo AND r.id_docente = :ambito)";
      default -> throw new IllegalStateException("El rol no revisa postulaciones");
    };
  }

  static int ambito() {
    var u = UsuarioActual.obligatorio();
    return u.rol().equals(Roles.COORDINADOR) ? u.idCarrera() : u.id();
  }

  /** Lo que la persona no puede ver se informa igual que lo que no existe. */
  static ReglaException noExiste() {
    return ReglaException.noEncontrado("La postulación no existe o no puedes verla.");
  }
}
