package ec.edu.uteq.sgac.concurso.postulaciones;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.concurso.archivos.Archivos;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Seguimiento de las postulaciones propias (CU-17; RF-017). Nadie ve por aquí las de otra persona. */
@Service
public class ConsultaPostulaciones {

  @Schema(name = "EstadoPostulacion", enumAsRef = true)
  public enum Estado { ENVIADA, ADMITIDA, NO_ADMITIDA, DESISTIDA, ANULADA, CALIFICADA, NO_SE_PRESENTO, GANADORA, NO_GANADORA, DESIERTA }

  @Schema(name = "EstadoDocumento", enumAsRef = true)
  public enum EstadoDocumento { PENDIENTE, APROBADO, OBSERVADO }

  @Schema(name = "ResumenPostulacion")
  public record Resumen(int id, String asignatura, String convocatoria, String carrera, Estado estado, OffsetDateTime enviadaEn) {}

  /**
   * Los datos académicos son declarados: nadie los ha comprobado en el SGA (RN-19).
   *
   * @param puedeDesistir mientras no lo citen a la oposición
   * @param minutosExposicion y de preguntas, según el reglamento de la convocatoria
   */
  @Schema(name = "Postulacion")
  public record Detalle(int id, Estado estado, @Schema(nullable = true) String motivoEstado, OffsetDateTime enviadaEn, int idConvocatoria, String convocatoria,
      LocalDate inscripcionHasta, String asignatura, @Schema(nullable = true) String docente, Declarados declarados, List<Documento> documentos, List<Cambio> historial,
      boolean puedeDesistir, @Schema(nullable = true) Citacion citacion, int minutosExposicion, int minutosPreguntas,
      @Schema(nullable = true) Resultado resultado) {}

  /** Solo después de publicarse (RF-026). */
  @Schema(name = "ResultadoPublicado")
  public record Resultado(int posicion, BigDecimal total, List<PuntajeObtenido> puntajes) {}

  @Schema(name = "PuntajeObtenido")
  public record PuntajeObtenido(String componente, BigDecimal puntaje, BigDecimal maximo) {}

  @Schema(name = "CitacionAOposicion")
  public record Citacion(String tema, OffsetDateTime fechaHora, String lugar) {}

  @Schema(name = "DatosDeclarados")
  public record Declarados(String carrera, int semestre, BigDecimal porcentajeMalla, BigDecimal calificacion, BigDecimal horasDisponibles, boolean practicaLaboral) {}

  /** @param correccion lo que admite el reglamento para reemplazarlo; nulo si no puede reemplazarse */
  @Schema(name = "DocumentoPresentado")
  public record Documento(int id, String tipo, String nombre, long tamano, EstadoDocumento estado, @Schema(nullable = true) String observacion,
      @Schema(nullable = true) Correccion correccion) {}

  @Schema(name = "CorreccionDeDocumento")
  public record Correccion(int tamanoMaximoKb, List<String> formatos) {}

  @Schema(name = "CambioDeEstado")
  public record Cambio(Estado estado, OffsetDateTime fecha) {}

  private record Fila(int id, Estado estado, String motivoEstado, OffsetDateTime enviadaEn, int idConvocatoria, String convocatoria, LocalDate inscripcionHasta,
      String asignatura, String docente, String carrera, int semestre, BigDecimal porcentajeMalla, BigDecimal calificacion, BigDecimal horasDisponibles, boolean practicaLaboral, boolean puedeDesistir, int minutosExposicion, int minutosPreguntas) {}

  /** Hasta la publicación, el estudiante solo sabe que ya fue calificado (RF-026). */
  private static final String ESTADO_VISIBLE = "CASE WHEN p.estado IN ('GANADORA', 'NO_GANADORA', 'DESIERTA') AND c.estado <> 'RESULTADOS_PUBLICADOS' THEN 'CALIFICADA' ELSE p.estado END AS estado";
  private static final Set<Estado> RESULTADOS = EnumSet.of(Estado.GANADORA, Estado.NO_GANADORA, Estado.DESIERTA);

  private final JdbcClient jdbc;
  private final Archivos archivos;

  ConsultaPostulaciones(JdbcClient jdbc, Archivos archivos) {
    this.jdbc = jdbc;
    this.archivos = archivos;
  }

  private Resultado resultado(int id) {
    var puntajes = jdbc.sql("""
        SELECT c.nombre AS componente, v.puntaje, c.puntaje_maximo AS maximo FROM seleccion.v_puntaje_componente v JOIN normativa.componente_evaluacion c USING (id_componente)
         WHERE v.id_postulacion = :id ORDER BY c.orden""").param("id", id).query(PuntajeObtenido.class).list();
    return jdbc.sql("SELECT posicion, puntaje_total FROM seleccion.resultado WHERE id_postulacion = :id").param("id", id)
        .query((f, i) -> new Resultado(f.getInt(1), f.getBigDecimal(2), puntajes)).single();
  }

  @Transactional(readOnly = true)
  public Pagina<Resumen> listar(int pagina, int tamano) {
    int numero = Math.max(0, pagina);
    int filas = Pagina.tamanoValido(tamano);
    int estudiante = UsuarioActual.obligatorio().id();
    long total = jdbc.sql("SELECT count(*) FROM seleccion.postulacion WHERE id_estudiante = :id").param("id", estudiante).query(Long.class).single();
    var contenido = jdbc.sql("""
        SELECT p.id_postulacion AS id, a.nombre AS asignatura, c.nombre AS convocatoria, k.nombre AS carrera, %s, p.enviada_en
          FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta) JOIN academico.asignatura a USING (id_asignatura)
          JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN academico.carrera k ON k.id_carrera = c.id_carrera
         WHERE p.id_estudiante = :id ORDER BY p.enviada_en DESC, p.id_postulacion DESC LIMIT :filas OFFSET :desde""".formatted(ESTADO_VISIBLE))
        .param("id", estudiante).param("filas", filas).param("desde", (long) numero * filas).query(Resumen.class).list();
    return new Pagina<>(contenido, numero, filas, total);
  }

  @Transactional(readOnly = true)
  public Detalle obtener(int id) {
    Fila f = jdbc.sql("""
        SELECT p.id_postulacion AS id, %s, p.motivo_estado, p.enviada_en, c.id_convocatoria, c.nombre AS convocatoria, c.inscripcion_hasta, a.nombre AS asignatura,
               (SELECT concat_ws(' ', u.titulo, u.nombres, u.apellidos) FROM academico.responsable_asignatura r JOIN seguridad.usuario u ON u.id_usuario = r.id_docente
                 WHERE r.id_asignatura = o.id_asignatura AND r.id_periodo = c.id_periodo LIMIT 1) AS docente,
               k.nombre AS carrera, p.semestre, p.porcentaje_malla, p.calificacion_asignatura AS calificacion, p.horas_disponibles, p.practica_laboral,
               p.estado IN ('ENVIADA', 'ADMITIDA') AND NOT EXISTS (SELECT 1 FROM seleccion.oposicion x WHERE x.id_postulacion = p.id_postulacion) AS puede_desistir, n.minutos_exposicion, n.minutos_preguntas
          FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta) JOIN academico.asignatura a USING (id_asignatura)
          JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN academico.carrera k ON k.id_carrera = p.id_carrera
          JOIN normativa.version_normativa n USING (id_version)
         WHERE p.id_postulacion = :id AND p.id_estudiante = :estudiante""".formatted(ESTADO_VISIBLE))
        .param("id", id).param("estudiante", UsuarioActual.obligatorio().id()).query(Fila.class).optional().orElseThrow(ConsultaPostulaciones::noExiste);
    var documentos = jdbc.sql("""
        SELECT d.id_documento, t.nombre, a.nombre_original, a.tamano_bytes, d.estado, d.observacion, t.tamano_max_kb,
               ARRAY(SELECT f.formato FROM normativa.formato_documento f WHERE f.id_tipo_documento = d.id_tipo_documento ORDER BY f.formato),
               d.estado = 'OBSERVADO' AND p.estado = 'ENVIADA' AND c.estado = 'PUBLICADA' AND soporte.fn_fecha_local() <= c.inscripcion_hasta
          FROM seleccion.documento_postulacion d JOIN normativa.tipo_documento t USING (id_tipo_documento) JOIN soporte.archivo a USING (id_archivo)
          JOIN seleccion.postulacion p USING (id_postulacion) JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
         WHERE d.id_postulacion = :id AND d.vigente ORDER BY t.orden, t.nombre""").param("id", id)
        .query((r, i) -> new Documento(r.getInt(1), r.getString(2), r.getString(3), r.getLong(4), EstadoDocumento.valueOf(r.getString(5)), r.getString(6),
            r.getBoolean(9) ? new Correccion(r.getInt(7), List.of((String[]) r.getArray(8).getArray())) : null)).list();
    // La auditoría ya guarda cada cambio con su fecha (RNF-003). El resultado cuenta desde que se publicó: de lo anterior solo se muestra el que se publicó
    var historial = jdbc.sql("""
        SELECT estado, CASE WHEN es_resultado THEN greatest(ocurrido_en, publicada_en) ELSE ocurrido_en END AS fecha FROM (
          SELECT id_auditoria, ocurrido_en, valor_nuevo->>'estado' AS estado, valor_nuevo->>'estado' IN ('GANADORA', 'NO_GANADORA', 'DESIERTA') AS es_resultado, publicada_en,
                 max(id_auditoria) FILTER (WHERE ocurrido_en <= publicada_en) OVER () AS ultimo_antes_de_publicar
            FROM soporte.auditoria CROSS JOIN (SELECT max(ocurrido_en) AS publicada_en FROM soporte.auditoria
                                                WHERE tabla = 'seleccion.convocatoria' AND id_registro = :convocatoria::text AND valor_nuevo->>'estado' = 'RESULTADOS_PUBLICADOS') publicacion
           WHERE tabla = 'seleccion.postulacion' AND id_registro = :id::text AND jsonb_exists(valor_nuevo, 'estado')) cambio
         WHERE NOT es_resultado OR ocurrido_en > publicada_en OR id_auditoria = ultimo_antes_de_publicar ORDER BY id_auditoria DESC""")
        .param("id", id).param("convocatoria", f.idConvocatoria()).query(Cambio.class).list();
    var citacion = jdbc.sql("SELECT tema, fecha_hora, lugar FROM seleccion.oposicion WHERE id_postulacion = :id").param("id", id).query(Citacion.class).optional().orElse(null);
    return new Detalle(f.id(), f.estado(), f.motivoEstado(), f.enviadaEn(), f.idConvocatoria(), f.convocatoria(), f.inscripcionHasta(), f.asignatura(), f.docente(),
        new Declarados(f.carrera(), f.semestre(), f.porcentajeMalla(), f.calificacion(), f.horasDisponibles(), f.practicaLaboral()), documentos, historial, f.puedeDesistir(), citacion,
        f.minutosExposicion(), f.minutosPreguntas(), RESULTADOS.contains(f.estado()) ? resultado(id) : null);
  }

  @Transactional(readOnly = true)
  public Archivos.Contenido documento(int id, int idDocumento) {
    return archivos.leer(jdbc.sql("""
        SELECT d.id_archivo FROM seleccion.documento_postulacion d JOIN seleccion.postulacion p USING (id_postulacion)
         WHERE d.id_documento = :documento AND p.id_postulacion = :id AND p.id_estudiante = :estudiante""")
        .param("documento", idDocumento).param("id", id).param("estudiante", UsuarioActual.obligatorio().id()).query(Integer.class).optional()
        .orElseThrow(ConsultaPostulaciones::noExiste));
  }

  static ReglaException noExiste() {
    return ReglaException.noEncontrado("La postulación no existe o no puedes verla.");
  }
}
