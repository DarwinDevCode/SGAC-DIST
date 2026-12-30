package ec.edu.uteq.sgac.concurso.convocatorias;

import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.Roles;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.comun.archivos.Archivos;
import ec.edu.uteq.sgac.concurso.normativa.Versiones;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lectura de las convocatorias. El coordinador ve las de su carrera; un estudiante, las publicadas de todas las carreras (RF-010).
 */
@Service
public class ConsultaConvocatorias {

  /** Las tres del modelo, más la inscripción abierta o cerrada, que depende de la fecha, y anulada, que es no conservar ninguna asignatura. */
  @Schema(name = "EtapaConvocatoria", enumAsRef = true)
  public enum Etapa { BORRADOR, PUBLICADA, INSCRIPCION_ABIERTA, INSCRIPCION_CERRADA, RESULTADOS_PUBLICADOS, ANULADA }

  @Schema(name = "TipoConvocatoria", enumAsRef = true)
  public enum Tipo { ORDINARIA, EXTRAORDINARIA }

  @Schema(name = "ResumenConvocatoria")
  public record Resumen(int id, String nombre, Tipo tipo, Etapa etapa, int idPeriodo, String periodo, int idCarrera, String carrera,
      @Schema(nullable = true) LocalDate inscripcionDesde, @Schema(nullable = true) LocalDate inscripcionHasta, List<AsignaturaOfertada> asignaturas) {}

  @Schema(name = "AsignaturaOfertada")
  public record AsignaturaOfertada(String nombre, int cupos) {}

  /** @param prorrogable publicada, sin citaciones y sin ninguna asignatura con el concurso terminado */
  @Schema(name = "Convocatoria")
  public record Detalle(int id, String nombre, Tipo tipo, Etapa etapa, int idPeriodo, String periodo, int idCarrera, String carrera,
      @Schema(nullable = true) LocalDate inscripcionDesde, @Schema(nullable = true) LocalDate inscripcionHasta, @Schema(nullable = true) LocalDate oposicionPrevista,
      @Schema(nullable = true) OffsetDateTime publicadaEn, Versiones.Version version, List<Oferta> ofertas, List<Actividad> calendario,
      @Schema(nullable = true) Bases bases, List<Modificacion> modificaciones, int revision, boolean prorrogable) {}

  @Schema(name = "TipoModificacion", enumAsRef = true)
  public enum TipoModificacion { PRORROGA, CORRECCION, RETIRO, ANULACION }

  /** Una corrección que cambia varios datos deja uno por cada dato, con el mismo motivo y la misma hora. */
  @Schema(name = "ModificacionDeConvocatoria")
  public record Modificacion(int id, TipoModificacion tipo, String motivo, @Schema(nullable = true) String anterior, @Schema(nullable = true) String nuevo, OffsetDateTime registradaEn) {}

  @Schema(name = "EstadoOferta", enumAsRef = true)
  public enum EstadoOferta { ACTIVA, RETIRADA, CONSOLIDADA, DESIERTA }

  @Schema(name = "Oferta")
  public record Oferta(int id, int idAsignatura, String codigo, String asignatura, int idModalidad, String modalidad, BigDecimal horasSemanales, int cupos,
      EstadoOferta estado, @Schema(nullable = true) String docente) {}

  @Schema(name = "ActividadCalendario")
  public record Actividad(String nombre, LocalDate fecha) {}

  @Schema(name = "Bases")
  public record Bases(String nombre, long tamano) {}

  private record Fila(int id, String nombre, Tipo tipo, Etapa etapa, int idPeriodo, String periodo, int idCarrera, String carrera, LocalDate inscripcionDesde,
      LocalDate inscripcionHasta, LocalDate oposicionPrevista, OffsetDateTime publicadaEn, int idVersion, String bases, Long tamanoBases, Integer idArchivoBases, int revision, boolean prorrogable) {}

  private static final String CONVOCATORIAS = """
      SELECT c.id_convocatoria AS id, c.nombre, c.tipo,
             CASE WHEN c.estado <> 'BORRADOR' AND NOT EXISTS (SELECT 1 FROM seleccion.oferta x WHERE x.id_convocatoria = c.id_convocatoria AND x.estado <> 'RETIRADA') THEN 'ANULADA'
                  WHEN e.etapa = 'PUBLICADA' AND soporte.fn_fecha_local() >= c.inscripcion_desde THEN 'INSCRIPCION_ABIERTA' ELSE e.etapa END AS etapa,
             c.id_periodo, p.nombre AS periodo, c.id_carrera, k.nombre AS carrera, c.inscripcion_desde, c.inscripcion_hasta, c.oposicion_prevista,
             c.publicada_en, c.id_version, a.nombre_original AS bases, a.tamano_bytes AS tamano_bases, c.id_archivo_bases, c.revision,
             c.estado = 'PUBLICADA' AND EXISTS (SELECT 1 FROM seleccion.oferta x WHERE x.id_convocatoria = c.id_convocatoria AND x.estado = 'ACTIVA')
             AND NOT EXISTS (SELECT 1 FROM seleccion.oferta x LEFT JOIN seleccion.postulacion USING (id_oferta) LEFT JOIN seleccion.oposicion y USING (id_postulacion)
                              WHERE x.id_convocatoria = c.id_convocatoria AND (x.estado IN ('CONSOLIDADA', 'DESIERTA') OR y.id_postulacion IS NOT NULL)) AS prorrogable
        FROM seleccion.convocatoria c JOIN seleccion.v_etapa_convocatoria e USING (id_convocatoria)
        JOIN academico.periodo_academico p ON p.id_periodo = c.id_periodo JOIN academico.carrera k ON k.id_carrera = c.id_carrera
        LEFT JOIN soporte.archivo a ON a.id_archivo = c.id_archivo_bases
       WHERE\s""";

  private final JdbcClient jdbc;
  private final Versiones versiones;
  private final Archivos archivos;

  ConsultaConvocatorias(JdbcClient jdbc, Versiones versiones, Archivos archivos) {
    this.jdbc = jdbc;
    this.versiones = versiones;
    this.archivos = archivos;
  }

  @Transactional(readOnly = true)
  public List<Resumen> listar() {
    List<Fila> filas = jdbc.sql(CONVOCATORIAS + alcance() + " ORDER BY c.inscripcion_desde DESC NULLS FIRST, c.id_convocatoria DESC")
        .param("carrera", UsuarioActual.obligatorio().idCarrera()).param("unidad", UsuarioActual.obligatorio().idUnidad()).query(Fila.class).list();
    if (filas.isEmpty()) return List.of();
    record Ofertada(int idConvocatoria, String nombre, int cupos) {}
    Map<Integer, List<AsignaturaOfertada>> asignaturas = jdbc.sql("""
        SELECT o.id_convocatoria, a.nombre, o.cupos FROM seleccion.oferta o JOIN academico.asignatura a USING (id_asignatura)
         WHERE o.id_convocatoria IN (:ids) AND o.estado <> 'RETIRADA' ORDER BY a.nombre""")
        .param("ids", filas.stream().map(Fila::id).toList()).query(Ofertada.class).stream()
        .collect(Collectors.groupingBy(Ofertada::idConvocatoria, Collectors.mapping(o -> new AsignaturaOfertada(o.nombre(), o.cupos()), Collectors.toList())));
    return filas.stream().map(f -> new Resumen(f.id(), f.nombre(), f.tipo(), f.etapa(), f.idPeriodo(), f.periodo(), f.idCarrera(), f.carrera(),
        f.inscripcionDesde(), f.inscripcionHasta(), asignaturas.getOrDefault(f.id(), List.of()))).toList();
  }

  @Transactional(readOnly = true)
  public Detalle obtener(int id) {
    Fila f = visible(id);
    List<Oferta> ofertas = jdbc.sql("""
        SELECT o.id_oferta AS id, o.id_asignatura, a.codigo, a.nombre AS asignatura, o.id_modalidad, m.nombre AS modalidad, o.horas_semanales, o.cupos,
               CASE WHEN :estudiante AND :etapa <> 'RESULTADOS_PUBLICADOS' AND o.estado IN ('CONSOLIDADA', 'DESIERTA') THEN 'ACTIVA' ELSE o.estado END AS estado,
               (SELECT concat_ws(' ', u.titulo, u.nombres, u.apellidos) FROM academico.responsable_asignatura r JOIN seguridad.usuario u ON u.id_usuario = r.id_docente
                 WHERE r.id_asignatura = o.id_asignatura AND r.id_periodo = :periodo LIMIT 1) AS docente
          FROM seleccion.oferta o JOIN academico.asignatura a USING (id_asignatura) JOIN normativa.modalidad m USING (id_modalidad)
         WHERE o.id_convocatoria = :id ORDER BY a.nombre, o.id_oferta""").param("id", id).param("periodo", f.idPeriodo())
        .param("estudiante", UsuarioActual.obligatorio().rol().equals(Roles.ESTUDIANTE)).param("etapa", f.etapa().name()).query(Oferta.class).list();
    List<Actividad> calendario = jdbc.sql("SELECT nombre, fecha FROM seleccion.actividad_calendario WHERE id_convocatoria = :id ORDER BY fecha, nombre")
        .param("id", id).query(Actividad.class).list();
    List<Modificacion> modificaciones = jdbc.sql("""
        SELECT id_modificacion AS id, tipo, motivo, valor_anterior AS anterior, valor_nuevo AS nuevo, registrada_en FROM seleccion.modificacion_convocatoria
         WHERE id_convocatoria = :id ORDER BY registrada_en DESC, id_modificacion""").param("id", id).query(Modificacion.class).list();
    return new Detalle(f.id(), f.nombre(), f.tipo(), f.etapa(), f.idPeriodo(), f.periodo(), f.idCarrera(), f.carrera(), f.inscripcionDesde(), f.inscripcionHasta(),
        f.oposicionPrevista(), f.publicadaEn(), versiones.obtener(f.idVersion()), ofertas, calendario,
        f.bases() == null ? null : new Bases(f.bases(), f.tamanoBases()), modificaciones, f.revision(), f.prorrogable());
  }

  @Transactional(readOnly = true)
  public Archivos.Contenido bases(int id) {
    Fila f = visible(id);
    if (f.idArchivoBases() == null) throw ReglaException.noEncontrado("La convocatoria aún no tiene bases.");
    return archivos.leer(f.idArchivoBases());
  }

  private static String alcance() {
    return switch (UsuarioActual.obligatorio().rol()) {
      case Roles.COORDINADOR -> "c.id_carrera = :carrera";
      case Roles.DECANO -> "k.id_unidad = :unidad AND c.estado <> 'BORRADOR'";
      case Roles.ESTUDIANTE -> "c.estado <> 'BORRADOR'";
      default -> throw new IllegalStateException("El rol no consulta convocatorias");
    };
  }

  /** Lo que la persona no puede ver se informa igual que lo que no existe. */
  private Fila visible(int id) {
    return jdbc.sql(CONVOCATORIAS + alcance() + " AND c.id_convocatoria = :id")
        .param("carrera", UsuarioActual.obligatorio().idCarrera()).param("unidad", UsuarioActual.obligatorio().idUnidad()).param("id", id).query(Fila.class).optional().orElseThrow(() -> ReglaException.noEncontrado("La convocatoria no existe o no puedes verla."));
  }
}
