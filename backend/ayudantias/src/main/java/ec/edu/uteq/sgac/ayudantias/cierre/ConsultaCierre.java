package ec.edu.uteq.sgac.ayudantias.cierre;

import ec.edu.uteq.sgac.ayudantias.cierre.Terminaciones.Causal;
import ec.edu.uteq.sgac.ayudantias.cierre.Terminaciones.Tipo;
import ec.edu.uteq.sgac.ayudantias.designacion.ConsultaAyudantias.Estado;
import ec.edu.uteq.sgac.comun.seguridad.Roles;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cómo va el cierre de una ayudantía y qué puede hacer en él quien consulta. */
@Service
public class ConsultaCierre {

  @Schema(name = "Incumplimiento")
  public record Incumplimiento(int id, LocalDate fecha, String descripcion, String docente, OffsetDateTime registradoEn) {}

  /** @param respaldo nombre del archivo adjunto */
  @Schema(name = "Terminacion")
  public record Terminacion(Tipo tipo, String causal, LocalDate fecha, @Schema(nullable = true) String detalle, @Schema(nullable = true) String resolucion, @Schema(nullable = true) String respaldo,
      String registradaPor, OffsetDateTime registradaEn) {}

  @Schema(name = "InformeFinal")
  public record InformeFinal(boolean favorable, @Schema(nullable = true) String comentario, String docente, OffsetDateTime registradoEn) {}

  /** @param emitidoEn nulo hasta que el ayudante lo obtiene; con él se fijan el código y las horas */
  @Schema(name = "Certificado")
  public record Certificado(String autorizadoPor, OffsetDateTime autorizadoEn, @Schema(nullable = true) String resolucion, @Schema(nullable = true) OffsetDateTime emitidoEn,
      @Schema(nullable = true) String codigo, @Schema(nullable = true) BigDecimal horas) {}

  @Schema(name = "AyudantiaRelacionada")
  public record Relacionada(int id, String estudiante) {}

  /**
   * @param desde primera fecha que admite un incumplimiento o una terminación
   * @param causales para registrar la terminación; vacías si quien consulta no puede registrarla
   */
  @Schema(name = "AccionesDeCierre")
  public record Acciones(boolean incumplimiento, boolean informeFinal, boolean terminacion, boolean reemplazo, boolean certificado, LocalDate desde, LocalDate hasta, List<Causal> causales) {}

  /**
   * @param umbral incumplimientos que se toleran
   * @param causalDePerdida los incumplimientos superan el umbral
   * @param faltante lo que falta para el certificado; nulo si está autorizado
   * @param reemplaza la ayudantía cuyo cupo ocupa
   * @param reemplazadaPor la que ocupa su cupo
   */
  @Schema(name = "Cierre")
  public record Cierre(List<Incumplimiento> incumplimientos, int umbral, boolean causalDePerdida, @Schema(nullable = true) Terminacion terminacion, @Schema(nullable = true) InformeFinal informeFinal,
      @Schema(nullable = true) Certificado certificado, @Schema(nullable = true) String faltante, BigDecimal horas, int actividadesSinAprobar, @Schema(nullable = true) Relacionada reemplaza,
      @Schema(nullable = true) Relacionada reemplazadaPor, Acciones acciones) {}

  private record Horas(BigDecimal aprobadas, int sinAprobar) {}

  private static final String PERSONA = "(SELECT concat_ws(' ', d.titulo, d.nombres, d.apellidos) FROM seguridad.usuario d WHERE d.id_usuario = %s)";
  private static final String RESOLUCION = "(SELECT r.organo || ', ' || r.numero || ' del ' || to_char(r.fecha, 'DD/MM/YYYY') FROM soporte.resolucion r WHERE r.id_resolucion = x.id_resolucion) AS resolucion";

  private final JdbcClient jdbc;
  private final Expediente expediente;
  private final Terminaciones terminaciones;

  ConsultaCierre(JdbcClient jdbc, Expediente expediente, Terminaciones terminaciones) {
    this.jdbc = jdbc;
    this.expediente = expediente;
    this.terminaciones = terminaciones;
  }

  @Transactional(readOnly = true)
  public Cierre obtener(int id) {
    var a = expediente.obtener(id);
    String rol = UsuarioActual.obligatorio().rol();
    var incumplimientos = jdbc.sql("SELECT id_incumplimiento AS id, fecha, descripcion, " + PERSONA.formatted("x.id_docente") + " AS docente, registrado_en FROM ayudantia.incumplimiento x"
        + " WHERE id_ayudantia = :id ORDER BY fecha DESC, id_incumplimiento DESC").param("id", id).query(Incumplimiento.class).list();
    var terminacion = jdbc.sql("SELECT k.tipo, k.descripcion AS causal, x.fecha, x.detalle, " + RESOLUCION + ", (SELECT nombre_original FROM soporte.archivo f WHERE f.id_archivo = x.id_archivo) AS respaldo, "
        + PERSONA.formatted("x.id_registrada_por") + " AS registrada_por, x.registrada_en FROM ayudantia.terminacion x JOIN normativa.causal_terminacion k USING (id_causal) WHERE x.id_ayudantia = :id")
        .param("id", id).query(Terminacion.class).optional().orElse(null);
    var informe = jdbc.sql("SELECT favorable, comentario, " + PERSONA.formatted("x.id_docente") + " AS docente, registrado_en FROM ayudantia.informe_final x WHERE id_ayudantia = :id")
        .param("id", id).query(InformeFinal.class).optional().orElse(null);
    var certificado = jdbc.sql("SELECT " + PERSONA.formatted("x.id_autorizado_por") + " AS autorizado_por, x.autorizado_en, " + RESOLUCION
        + ", x.emitido_en, x.codigo, x.horas_certificadas AS horas FROM ayudantia.certificado x WHERE id_ayudantia = :id").param("id", id).query(Certificado.class).optional().orElse(null);
    Horas horas = jdbc.sql("SELECT coalesce(sum(horas) FILTER (WHERE estado = 'APROBADA'), 0) AS aprobadas, count(*) FILTER (WHERE estado <> 'APROBADA') AS sin_aprobar FROM ayudantia.actividad WHERE id_ayudantia = :id")
        .param("id", id).query(Horas.class).single();
    boolean propia = rol.equals(Roles.ESTUDIANTE);
    var reemplaza = propia ? null : relacionada("a.id_ayudantia = (SELECT id_reemplaza_a FROM ayudantia.ayudantia WHERE id_ayudantia = :id)", id);
    var reemplazadaPor = propia ? null : relacionada("a.id_reemplaza_a = :id", id);
    boolean activa = a.estado() == Estado.ACTIVA;
    boolean termina = rol.equals(Roles.COORDINADOR) && activa;
    var acciones = new Acciones(rol.equals(Roles.DOCENTE) && activa && !a.hoy().isBefore(a.inicio()),
        rol.equals(Roles.DOCENTE) && certificado == null && a.estado() != Estado.TERMINADA_PERDIDA && (!activa || a.hoy().isAfter(a.periodoHasta())),
        termina, rol.equals(Roles.COORDINADOR) && a.terminoAntes() && reemplazadaPor == null && !a.hoy().isAfter(a.periodoHasta()), propia && certificado != null, a.desde(), a.hasta(),
        termina ? terminaciones.causales(a.idVersion()) : List.of());
    return new Cierre(incumplimientos, a.umbral(), incumplimientos.size() > a.umbral(), terminacion, informe, certificado, faltante(a.estado(), informe == null ? null : informe.favorable(), certificado != null),
        horas.aprobadas(), horas.sinAprobar(), reemplaza, reemplazadaPor, acciones);
  }

  /** Lo que impide el certificado (RF-039, RN-20). Nulo si ya está autorizado. */
  static String faltante(Estado estado, Boolean favorable, boolean autorizado) {
    if (estado == Estado.TERMINADA_PERDIDA) return "La ayudantía terminó por pérdida y no tiene certificado.";
    if (favorable == null) return "Falta el informe final del docente.";
    if (!favorable) return "El informe final del docente no fue favorable.";
    return autorizado ? null : "Falta la autorización del Decano.";
  }

  private Relacionada relacionada(String condicion, int id) {
    return jdbc.sql("SELECT a.id_ayudantia AS id, u.nombres || ' ' || u.apellidos AS estudiante FROM ayudantia.ayudantia a JOIN seleccion.postulacion p USING (id_postulacion) JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante WHERE "
        + condicion).param("id", id).query(Relacionada.class).optional().orElse(null);
  }
}
