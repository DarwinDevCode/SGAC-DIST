package ec.edu.uteq.sgac.ayudantias.seguimiento;

import ec.edu.uteq.sgac.ayudantias.designacion.Alcance;
import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.seguridad.Roles;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Informes de labores del ayudante y su revisión por el docente (CU-38 y CU-39; RF-032, RF-033). */
@Service
public class Informes {
  private static final int RESUMEN_MAXIMO = 5000;

  @Schema(name = "EstadoInforme", enumAsRef = true)
  public enum Estado { ENVIADO, APROBADO, OBSERVADO }

  /**
   * Período del que se presenta un informe, según la versión normativa de la convocatoria.
   *
   * @param terminado si ya se puede enviar: antes faltarían actividades por incluir
   * @param sinAprobar actividades del período que no se incluirían por no estar aprobadas
   */
  @Schema(name = "PeriodoDeInforme")
  public record Periodo(LocalDate desde, LocalDate hasta, boolean terminado, int aprobadas, BigDecimal horas, int sinAprobar, @Schema(nullable = true) Integer idInforme,
      @Schema(nullable = true) Estado estado) {}

  @Schema(name = "PeriodosDeInforme")
  public record Periodos(List<Periodo> periodos, boolean activa) {}

  @Schema(name = "ResumenInforme")
  public record Resumen(int id, int idAyudantia, String estudiante, String asignatura, LocalDate desde, LocalDate hasta, Estado estado, OffsetDateTime enviadoEn, BigDecimal horas) {}

  /**
   * @param observacion la última del docente; se conserva mientras el informe corregido espera otra revisión
   * @param sinAprobar actividades del período que no suman, observadas o por validar
   * @param observadas cuántas de ellas están observadas: si se aprueba el informe, quedan cerradas
   */
  @Schema(name = "Informe")
  public record Detalle(int id, int idAyudantia, String estudiante, String asignatura, LocalDate desde, LocalDate hasta, Estado estado, String resumen, OffsetDateTime enviadoEn,
      @Schema(nullable = true) String observacion, @Schema(nullable = true) String revisor, @Schema(nullable = true) OffsetDateTime revisadoEn, BigDecimal horas,
      List<ConsultaActividades.Resumen> actividades, int sinAprobar, int observadas, boolean editable, int revision) {}

  @Schema(name = "NuevoInforme")
  public record NuevoInforme(LocalDate desde, String resumen) {}

  @Schema(name = "CorreccionDeInforme")
  public record Correccion(String resumen, int revision) {}

  /** @param observadas al aprobar, cuántas actividades observadas confirma el docente que no se sumarán */
  @Schema(name = "RevisionDeInforme")
  public record Revision(@Schema(allowableValues = {"APROBADO", "OBSERVADO"}) Estado decision, @Schema(nullable = true) String observacion, @Schema(nullable = true) Integer observadas, int revision) {}

  private record Fila(int id, int idAyudantia, String estudiante, String asignatura, LocalDate desde, LocalDate hasta, Estado estado, String resumen, OffsetDateTime enviadoEn, String observacion,
      String revisor, OffsetDateTime revisadoEn, BigDecimal horas, int sinAprobar, int observadas, int revision) {}

  private static final String INFORMES = """
      \sFROM ayudantia.informe_labores i JOIN ayudantia.ayudantia a USING (id_ayudantia) JOIN seleccion.postulacion p USING (id_postulacion) JOIN seleccion.oferta o USING (id_oferta)
       JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN academico.asignatura s USING (id_asignatura) JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante WHERE\s""";
  private static final String COLUMNAS = """
      SELECT i.id_informe AS id, a.id_ayudantia, u.nombres || ' ' || u.apellidos AS estudiante, s.nombre AS asignatura, i.desde, i.hasta, i.estado, i.enviado_en,
             (SELECT coalesce(sum(horas), 0) FROM ayudantia.actividad x WHERE x.id_informe = i.id_informe) AS horas""";

  private final JdbcClient jdbc;
  private final AyudantiaPropia ayudantias;
  private final BandejaSalida bandeja;

  Informes(JdbcClient jdbc, AyudantiaPropia ayudantias, BandejaSalida bandeja) {
    this.jdbc = jdbc;
    this.ayudantias = ayudantias;
    this.bandeja = bandeja;
  }

  /** Los que ya empezaron, del más reciente al más antiguo. */
  @Transactional(readOnly = true)
  public Periodos periodos(int idAyudantia) {
    var a = ayudantias.obtener(idAyudantia);
    List<Periodo> periodos = new ArrayList<>();
    for (LocalDate desde = a.inicio(); !desde.isAfter(a.fin()) && !desde.isAfter(a.hoy()); ) {
      LocalDate hasta = fin(a, desde);
      periodos.addFirst(jdbc.sql("""
          SELECT CAST(:desde AS date) AS desde, CAST(:hasta AS date) AS hasta, CAST(:hasta AS date) <= CAST(:hoy AS date) AS terminado, count(*) FILTER (WHERE x.estado = 'APROBADA') AS aprobadas,
                 coalesce(sum(x.horas) FILTER (WHERE x.estado = 'APROBADA'), 0) AS horas, count(*) FILTER (WHERE x.estado <> 'APROBADA') AS sin_aprobar,
                 (SELECT id_informe FROM ayudantia.informe_labores WHERE id_ayudantia = :id AND desde = :desde) AS id_informe,
                 (SELECT estado FROM ayudantia.informe_labores WHERE id_ayudantia = :id AND desde = :desde) AS estado
            FROM ayudantia.actividad x WHERE x.id_ayudantia = :id AND x.fecha BETWEEN :desde AND :hasta""")
          .param("id", a.id()).param("desde", desde).param("hasta", hasta).param("hoy", a.hoy()).query(Periodo.class).single());
      desde = hasta.plusDays(1);
    }
    return new Periodos(periodos, a.activa());
  }

  /** Los que esperan revisión van del más antiguo al más reciente; los demás, al revés. */
  @Transactional(readOnly = true)
  public Pagina<Resumen> listar(Estado estado, int pagina, int tamano) {
    var filtro = new StringBuilder(INFORMES).append(Alcance.condicion());
    Map<String, Object> valores = Alcance.valores();
    if (estado != null) {
      filtro.append(" AND i.estado = :estado");
      valores.put("estado", estado.name());
    }
    int numero = Math.max(0, pagina);
    int filas = Pagina.tamanoValido(tamano);
    long total = jdbc.sql("SELECT count(*)" + filtro).params(valores).query(Long.class).single();
    String orden = " ORDER BY i.enviado_en " + (estado == Estado.ENVIADO ? "" : "DESC") + ", i.id_informe LIMIT :filas OFFSET :desde";
    return new Pagina<>(jdbc.sql(COLUMNAS + filtro + orden).params(valores).param("filas", filas).param("desde", (long) numero * filas).query(Resumen.class).list(), numero, filas, total);
  }

  @Transactional(readOnly = true)
  public Detalle obtener(int id) {
    Fila f = jdbc.sql(COLUMNAS + """
        , i.resumen, i.observacion, (SELECT concat_ws(' ', d.titulo, d.nombres, d.apellidos) FROM seguridad.usuario d WHERE d.id_usuario = i.id_docente) AS revisor, i.revisado_en, i.revision,
          (SELECT count(*) FROM ayudantia.actividad x WHERE x.id_ayudantia = i.id_ayudantia AND x.fecha BETWEEN i.desde AND i.hasta AND x.estado <> 'APROBADA') AS sin_aprobar,
          (SELECT count(*) FROM ayudantia.actividad x WHERE x.id_ayudantia = i.id_ayudantia AND x.fecha BETWEEN i.desde AND i.hasta AND x.estado = 'OBSERVADA') AS observadas
        """ + INFORMES + Alcance.condicion() + " AND i.id_informe = :id").params(Alcance.valores()).param("id", id).query(Fila.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("El informe no existe."));
    var actividades = jdbc.sql(ConsultaActividades.RESUMEN + ConsultaActividades.ACTIVIDADES + "x.id_informe = :id ORDER BY x.fecha, x.hora_inicio").param("id", id).query(ConsultaActividades.Resumen.class).list();
    return new Detalle(f.id(), f.idAyudantia(), f.estudiante(), f.asignatura(), f.desde(), f.hasta(), f.estado(), f.resumen(), f.enviadoEn(), f.observacion(), f.revisor(), f.revisadoEn(), f.horas(),
        actividades, f.sinAprobar(), f.observadas(), UsuarioActual.obligatorio().rol().equals(Roles.ESTUDIANTE) && f.estado() == Estado.OBSERVADO, f.revision());
  }

  /** Incluye las actividades aprobadas del período. Las que se aprueben mientras espera la revisión se agregan solas (RF-032). */
  @Transactional
  public int enviar(int idAyudantia, NuevoInforme n) {
    var a = ayudantias.bloquear(idAyudantia);
    a.exigirActiva();
    Periodo p = periodos(a.id()).periodos().stream().filter(x -> x.desde().equals(n.desde())).findFirst().orElse(null);
    new Errores().si(p == null, "desde", "Elige el período.").si(p != null && !p.terminado(), "desde", "Podrás enviarlo desde el último día del período.")
        .texto(n.resumen(), RESUMEN_MAXIMO, "resumen", "Escribe el resumen y las novedades.").lanzar();
    if (p.idInforme() != null) throw ReglaException.conflicto("Ya enviaste el informe de ese período.");
    int id = jdbc.sql("INSERT INTO ayudantia.informe_labores (id_ayudantia, desde, hasta, resumen) VALUES (:id, :desde, :hasta, :resumen) RETURNING id_informe")
        .param("id", a.id()).param("desde", p.desde()).param("hasta", p.hasta()).param("resumen", n.resumen().strip()).query(Integer.class).single();
    jdbc.sql("UPDATE ayudantia.actividad SET id_informe = :informe WHERE id_ayudantia = :id AND estado = 'APROBADA' AND fecha BETWEEN :desde AND :hasta")
        .param("informe", id).param("id", a.id()).param("desde", p.desde()).param("hasta", p.hasta()).update();
    return id;
  }

  @Transactional
  public void corregir(int id, Correccion c) {
    Detalle d = bloquear(id, c.revision());
    if (d.estado() != Estado.OBSERVADO) throw ReglaException.conflicto("Solo se corrige un informe observado.");
    new Errores().texto(c.resumen(), RESUMEN_MAXIMO, "resumen", "Escribe el resumen y las novedades.").lanzar();
    jdbc.sql("UPDATE ayudantia.informe_labores SET resumen = :resumen, estado = 'ENVIADO', enviado_en = now(), id_docente = NULL, revisado_en = NULL, revision = revision + 1 WHERE id_informe = :id")
        .param("resumen", c.resumen().strip()).param("id", id).update();
  }

  /** Lo aprobado es definitivo. Por eso antes no puede quedar ninguna actividad del período esperando la validación: después ya no sumaría. */
  @Transactional
  public void revisar(int id, Revision r) {
    Detalle d = bloquear(id, r.revision());
    boolean observa = r.decision() == Estado.OBSERVADO;
    if (r.decision() == null || r.decision() == Estado.ENVIADO) throw ReglaException.conflicto("Elige si apruebas u observas el informe.");
    if (d.estado() == Estado.APROBADO) throw ReglaException.conflicto("El informe ya está aprobado y no puede cambiar.");
    if (d.estado() != Estado.ENVIADO) throw ReglaException.conflicto("El ayudante aún no reenvía el informe.");
    if (!observa) exigirRevisadas(d, r.observadas());
    if (observa) new Errores().texto(r.observacion(), Actividades.OBSERVACION_MAXIMO, "observacion", "Escribe la observación para el ayudante.").lanzar();
    jdbc.sql("UPDATE ayudantia.informe_labores SET estado = :estado, observacion = :observacion, id_docente = :docente, revisado_en = now(), revision = revision + 1 WHERE id_informe = :id")
        .param("estado", r.decision().name()).param("observacion", observa ? r.observacion().strip() : null).param("docente", UsuarioActual.obligatorio().id()).param("id", id).update();
    int estudiante = ayudantias.obtener(d.idAyudantia()).idEstudiante();
    bandeja.registrar(Topologia.INFORME_REVISADO, "ayudantia.informe_labores", id,
        Map.of("idInforme", id, "idAyudantia", d.idAyudantia(), "asignatura", d.asignatura(), "desde", d.desde(), "hasta", d.hasta(), "decision", r.decision(), "destinatarios", List.of(estudiante)));
  }

  /** Las observadas no lo impiden, pero quedan cerradas y sin sumar: el docente lo confirma sabiendo cuántas son. */
  private static void exigirRevisadas(Detalle d, Integer confirmadas) {
    int pendientes = d.sinAprobar() - d.observadas();
    if (pendientes == 1) throw ReglaException.conflicto("Valida primero la actividad pendiente de este período.");
    if (pendientes > 1) throw ReglaException.conflicto("Valida primero las " + pendientes + " actividades pendientes de este período.");
    if (d.observadas() != (confirmadas == null ? 0 : confirmadas)) {
      throw ReglaException.conflicto(switch (d.observadas()) {
        case 0 -> "Ya no hay actividades observadas en este período. Vuelve a abrir el informe.";
        case 1 -> "Hay 1 actividad observada en este período. Si apruebas ahora, no se sumará.";
        default -> "Hay " + d.observadas() + " actividades observadas en este período. Si apruebas ahora, no se sumarán.";
      });
    }
  }

  private Detalle bloquear(int id, int revision) {
    int ayudantia = jdbc.sql("SELECT id_ayudantia FROM ayudantia.informe_labores WHERE id_informe = :id").param("id", id).query(Integer.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("El informe no existe."));
    ayudantias.bloquear(ayudantia);
    Detalle d = obtener(id);
    if (d.revision() != revision) throw ReglaException.conflicto("El informe cambió mientras lo tenías abierto. Vuelve a abrirlo.");
    return d;
  }

  /** Los períodos siguen el calendario; el primero y el último se recortan a la ayudantía. */
  private static LocalDate fin(AyudantiaPropia.Datos a, LocalDate desde) {
    LocalDate fin = switch (a.periodicidad()) {
      case "SEMANAL" -> Planificacion.lunes(desde).plusDays(6);
      case "QUINCENAL" -> desde.getDayOfMonth() <= 15 ? desde.withDayOfMonth(15) : desde.with(TemporalAdjusters.lastDayOfMonth());
      case "MENSUAL" -> desde.with(TemporalAdjusters.lastDayOfMonth());
      default -> a.fin();
    };
    return fin.isAfter(a.fin()) ? a.fin() : fin;
  }
}
