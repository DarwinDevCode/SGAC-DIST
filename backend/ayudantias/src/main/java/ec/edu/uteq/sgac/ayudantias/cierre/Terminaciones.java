package ec.edu.uteq.sgac.ayudantias.cierre;

import ec.edu.uteq.sgac.ayudantias.designacion.ConsultaAyudantias.Estado;
import ec.edu.uteq.sgac.comun.archivos.Archivos;
import ec.edu.uteq.sgac.comun.archivos.Archivos.Formato;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.resoluciones.Resoluciones;
import ec.edu.uteq.sgac.comun.resoluciones.Resoluciones.Resolucion;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

/** Pérdida de una ayudantía o finalización antes de tiempo (CU-41; RF-035, RF-063). Libera el cupo para un reemplazo (RN-16). */
@Service
public class Terminaciones {
  private static final List<Formato> FORMATOS = List.of(Formato.PDF, Formato.JPG, Formato.PNG);
  private static final int DETALLE_MAXIMO = 500;

  @Schema(name = "TipoDeCausal", enumAsRef = true)
  public enum Tipo { PERDIDA, FINALIZACION }

  @Schema(name = "CausalDeTerminacion")
  public record Causal(int id, Tipo tipo, String descripcion) {}

  @Schema(name = "NuevaTerminacion")
  public record Nueva(@Schema(nullable = true) Integer idCausal, @Schema(nullable = true) LocalDate fecha, @Schema(nullable = true) String detalle, @Schema(nullable = true) Resolucion resolucion) {}

  record Terminada(int idAyudantia, int idPostulacion, Estado estado, int idCausal, String causal, LocalDate fecha, String asignatura, List<Integer> destinatarios) {}

  private final JdbcClient jdbc;
  private final Expediente expediente;
  private final Resoluciones resoluciones;
  private final Archivos archivos;
  private final BandejaSalida bandeja;
  private final DataSize maximo;

  Terminaciones(JdbcClient jdbc, Expediente expediente, Resoluciones resoluciones, Archivos archivos, BandejaSalida bandeja, @Value("${sgac.ayudantias.evidencias.maximo}") DataSize maximo) {
    this.jdbc = jdbc;
    this.expediente = expediente;
    this.resoluciones = resoluciones;
    this.archivos = archivos;
    this.bandeja = bandeja;
    this.maximo = maximo;
  }

  @Transactional
  public void registrar(int id, Nueva t, MultipartFile respaldo) {
    var a = expediente.bloquear(id);
    if (a.estado() != Estado.ACTIVA) throw ReglaException.conflicto("La ayudantía ya terminó.");
    Causal causal = causales(a.idVersion()).stream().filter(c -> t.idCausal() != null && c.id() == t.idCausal()).findFirst().orElse(null);
    boolean pierde = causal != null && causal.tipo() == Tipo.PERDIDA;
    boolean conResolucion = indicada(t.resolucion());
    // Lo que ya se validó cuenta como horas cumplidas: la ayudantía no pudo terminar antes
    LocalDate ultima = jdbc.sql("SELECT max(fecha) FROM ayudantia.actividad WHERE id_ayudantia = :id AND estado = 'APROBADA'").param("id", id).query(LocalDate.class).optional().orElse(null);
    var errores = new Errores().si(causal == null, "idCausal", "Elige la causa.").si(t.fecha() == null, "fecha", "Indica la fecha.")
        .si(t.fecha() != null && (t.fecha().isBefore(a.desde()) || t.fecha().isAfter(a.hasta())), "fecha", Fechas.entre(a.desde(), a.hasta()))
        .si(t.fecha() != null && ultima != null && t.fecha().isBefore(ultima), "fecha", "Hay actividades validadas hasta el " + (ultima == null ? "" : Fechas.DIA.format(ultima)) + ".")
        .si(t.detalle() != null && t.detalle().strip().length() > DETALLE_MAXIMO, "detalle", "Usa como máximo " + DETALLE_MAXIMO + " caracteres.")
        .si(causal != null && !pierde && !conResolucion && respaldo == null, "archivo", "Adjunta el respaldo o indica la resolución.");
    if (pierde || conResolucion) Resoluciones.validar(errores, t.resolucion());
    errores.lanzar();

    Integer resolucion = conResolucion ? resoluciones.registrar(a.idUnidad(), t.resolucion(), null) : null;
    jdbc.sql("""
        INSERT INTO ayudantia.terminacion (id_ayudantia, id_causal, fecha, detalle, id_resolucion, id_archivo, id_registrada_por)
        VALUES (:id, :causal, :fecha, :detalle, :resolucion, :archivo, :quien)""").param("id", id).param("causal", causal.id()).param("fecha", t.fecha())
        .param("detalle", t.detalle() == null || t.detalle().isBlank() ? null : t.detalle().strip()).param("resolucion", resolucion).param("archivo", respaldo == null ? null : guardar(respaldo))
        .param("quien", UsuarioActual.obligatorio().id()).update();
    Estado estado = pierde ? Estado.TERMINADA_PERDIDA : Estado.FINALIZADA_ANTICIPADA;
    jdbc.sql("UPDATE ayudantia.ayudantia SET estado = :estado WHERE id_ayudantia = :id").param("estado", estado.name()).param("id", id).update();
    bandeja.registrar(Topologia.AYUDANTIA_TERMINADA, "ayudantia.terminacion", id,
        new Terminada(id, a.idPostulacion(), estado, causal.id(), causal.descripcion(), t.fecha(), a.asignatura(), List.of(a.idEstudiante())));
  }

  /** Las del reglamento de su convocatoria (RN-23). */
  @Transactional(readOnly = true)
  public List<Causal> causales(int idVersion) {
    return jdbc.sql("SELECT id_causal AS id, tipo, descripcion FROM normativa.causal_terminacion WHERE id_version = :version ORDER BY tipo DESC, id_causal").param("version", idVersion).query(Causal.class).list();
  }

  @Transactional(readOnly = true)
  public Archivos.Contenido respaldo(int id) {
    expediente.obtener(id);
    return archivos.leer(jdbc.sql("SELECT id_archivo FROM ayudantia.terminacion WHERE id_ayudantia = :id AND id_archivo IS NOT NULL").param("id", id).query(Integer.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("No se adjuntó un respaldo.")));
  }

  static boolean indicada(Resolucion r) {
    return r != null && (r.fecha() != null || r.organo() != null && !r.organo().isBlank() || r.numero() != null && !r.numero().isBlank());
  }

  private int guardar(MultipartFile m) {
    try {
      return archivos.guardar("terminaciones", m.getOriginalFilename(), m.getBytes(), FORMATOS, maximo, "archivo");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
