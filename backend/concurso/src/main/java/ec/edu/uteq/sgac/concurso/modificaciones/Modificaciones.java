package ec.edu.uteq.sgac.concurso.modificaciones;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.concurso.convocatorias.ConsultaConvocatorias.EstadoOferta;
import ec.edu.uteq.sgac.concurso.convocatorias.ConsultaConvocatorias.TipoModificacion;
import ec.edu.uteq.sgac.concurso.convocatorias.EdicionConvocatoria.Actividad;
import ec.edu.uteq.sgac.concurso.convocatorias.ValidacionConvocatoria;
import ec.edu.uteq.sgac.concurso.postulaciones.CambioDeEstado;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cambios a una convocatoria ya publicada: con motivo, con lo que había antes y con aviso a los postulantes (CU-14; RF-058). */
@Service
public class Modificaciones {
  private static final int MOTIVO_MAXIMO = 500;
  private static final int DETALLE_MAXIMO = 300;
  private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");
  private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  @Schema(name = "Prorroga")
  public record Prorroga(LocalDate inscripcionHasta, String motivo) {}

  @Schema(name = "CuposDeOferta")
  public record Cupos(int idOferta, Integer cupos) {}

  /** @param revision la de la convocatoria que se estaba viendo: trae todos los valores, no solo los que cambian */
  @Schema(name = "CorreccionDeConvocatoria")
  public record Correccion(LocalDate oposicionPrevista, List<Cupos> cupos, List<Actividad> calendario, String motivo, int revision) {
    public Correccion {
      cupos = cupos == null ? List.of() : cupos;
      calendario = calendario == null ? List.of() : calendario;
    }
  }

  @Schema(name = "RetiroDeAsignatura")
  public record Retiro(int idOferta, String motivo) {}

  @Schema(name = "AnulacionDeConvocatoria")
  public record Anulacion(String motivo) {}

  private record Oferta(int id, String asignatura, int cupos, EstadoOferta estado) {}

  private record Convocatoria(int id, String nombre, String estado, LocalDate inscripcionHasta, LocalDate oposicionPrevista, int diasCitacion, int revision) {}

  private record Publicada(Convocatoria convocatoria, List<Oferta> ofertas) {
    boolean conConcursoCerrado() {
      return ofertas.stream().anyMatch(o -> o.estado() == EstadoOferta.CONSOLIDADA || o.estado() == EstadoOferta.DESIERTA);
    }
  }

  /** Una de las dos partes falta cuando algo se agrega o se quita. */
  private record Cambio(String anterior, String nuevo) {}

  private record DatosEvento(int idConvocatoria, String convocatoria, TipoModificacion tipo, String detalle, List<Integer> destinatarios) {}

  private final JdbcClient jdbc;
  private final BandejaSalida bandeja;
  private final CambioDeEstado cambioDeEstado;

  Modificaciones(JdbcClient jdbc, BandejaSalida bandeja, CambioDeEstado cambioDeEstado) {
    this.jdbc = jdbc;
    this.bandeja = bandeja;
    this.cambioDeEstado = cambioDeEstado;
  }

  /**
   * También reabre una inscripción que ya terminó, mientras nadie esté citado ni se cierre el concurso de una asignatura. Entre el nuevo
   * cierre y la oposición debe caber la anticipación de las citaciones (RN-07).
   */
  @Transactional
  public void prorrogar(int id, Prorroga d) {
    Publicada p = bloquear(id);
    if (p.conConcursoCerrado()) throw ReglaException.conflicto("El concurso de una asignatura ya terminó: la inscripción no se puede prorrogar.");
    if (hayCitaciones(id)) throw ReglaException.conflicto("Ya hay citaciones registradas: prorrogar alteraría su orden.");
    Convocatoria c = p.convocatoria();
    LocalDate hasta = d.inscripcionHasta();
    var errores = motivo(d.motivo()).si(hasta == null, "inscripcionHasta", "Indica el nuevo fin de la inscripción.");
    if (hasta != null) {
      errores.si(!hasta.isAfter(c.inscripcionHasta()), "inscripcionHasta", "Debe ser posterior al fin actual, el %s.".formatted(FECHA.format(c.inscripcionHasta())))
          .si(hasta.isBefore(LocalDate.now(ZONA)), "inscripcionHasta", "La fecha ya pasó.")
          .si(hasta.isAfter(c.oposicionPrevista().minusDays(c.diasCitacion())), "inscripcionHasta", "Deja al menos %d %s antes de la oposición o corrige antes esa fecha.".formatted(c.diasCitacion(), c.diasCitacion() == 1 ? "día" : "días"));
    }
    errores.lanzar();
    String nuevo = "Fin de inscripción: " + FECHA.format(hasta);
    registrar(id, TipoModificacion.PRORROGA, d.motivo(), new Cambio("Fin de inscripción: " + FECHA.format(c.inscripcionHasta()), nuevo));
    jdbc.sql("UPDATE seleccion.convocatoria SET inscripcion_hasta = :hasta, revision = revision + 1 WHERE id_convocatoria = :id").param("hasta", hasta).param("id", id).update();
    avisar(c, TipoModificacion.PRORROGA, nuevo, postulantes(id));
  }

  /** Fecha de la oposición, cupos y calendario. La versión normativa, la carrera y el período no cambian (RN-23). */
  @Transactional
  public void corregir(int id, Correccion d) {
    Publicada p = bloquear(id);
    Convocatoria c = p.convocatoria();
    if (c.revision() != d.revision()) throw ReglaException.conflicto("La convocatoria cambió desde que la abriste. Vuelve a abrirla para ver los cambios.");
    var errores = motivo(d.motivo()).si(d.oposicionPrevista() == null, "oposicionPrevista", "Indica la fecha prevista de la oposición.")
        .si(d.oposicionPrevista() != null && !d.oposicionPrevista().isAfter(c.inscripcionHasta()), "oposicionPrevista", "La oposición debe ser posterior al fin de la inscripción.");
    ValidacionConvocatoria.calendario(errores, d.calendario());
    var ofertas = p.ofertas().stream().collect(Collectors.toMap(Oferta::id, Function.identity()));
    for (var x : d.cupos()) {
      Oferta o = ofertas.get(x.idOferta());
      errores.si(o == null || o.estado() != EstadoOferta.ACTIVA, "cupos[" + x.idOferta() + "]", "Esta asignatura ya no admite cambios.")
          .si(x.cupos() == null || x.cupos() < 1 || x.cupos() > Short.MAX_VALUE, "cupos[" + x.idOferta() + "]", "Indica al menos un cupo.");
    }
    errores.lanzar();

    List<Cambio> cambios = new ArrayList<>();
    if (!d.oposicionPrevista().equals(c.oposicionPrevista())) cambios.add(new Cambio(oposicion(c.oposicionPrevista()), oposicion(d.oposicionPrevista())));
    List<Cupos> nuevosCupos = d.cupos().stream().filter(x -> x.cupos() != ofertas.get(x.idOferta()).cupos()).toList();
    nuevosCupos.forEach(x -> cambios.add(new Cambio(cupos(ofertas.get(x.idOferta()), ofertas.get(x.idOferta()).cupos()), cupos(ofertas.get(x.idOferta()), x.cupos()))));
    Set<Actividad> antes = new HashSet<>(jdbc.sql("SELECT nombre, fecha FROM seleccion.actividad_calendario WHERE id_convocatoria = :id").param("id", id).query(Actividad.class).list());
    Set<Actividad> ahora = d.calendario().stream().map(a -> new Actividad(a.nombre().strip(), a.fecha())).collect(Collectors.toSet());
    List<Actividad> quitadas = antes.stream().filter(a -> !ahora.contains(a)).toList();
    List<Actividad> agregadas = ahora.stream().filter(a -> !antes.contains(a)).toList();
    quitadas.forEach(a -> cambios.add(new Cambio(actividad(a), null)));
    agregadas.forEach(a -> cambios.add(new Cambio(null, actividad(a))));
    if (cambios.isEmpty()) throw ReglaException.conflicto("No hay cambios que guardar.");

    registrar(id, TipoModificacion.CORRECCION, d.motivo(), cambios.toArray(Cambio[]::new));
    jdbc.sql("UPDATE seleccion.convocatoria SET oposicion_prevista = :oposicion, revision = revision + 1 WHERE id_convocatoria = :id").param("oposicion", d.oposicionPrevista()).param("id", id).update();
    nuevosCupos.forEach(x -> jdbc.sql("UPDATE seleccion.oferta SET cupos = :cupos WHERE id_oferta = :oferta").param("cupos", x.cupos()).param("oferta", x.idOferta()).update());
    quitadas.forEach(a -> jdbc.sql("DELETE FROM seleccion.actividad_calendario WHERE id_convocatoria = :id AND nombre = :nombre AND fecha = :fecha")
        .param("id", id).param("nombre", a.nombre()).param("fecha", a.fecha()).update());
    agregadas.forEach(a -> jdbc.sql("INSERT INTO seleccion.actividad_calendario (id_convocatoria, nombre, fecha) VALUES (:id, :nombre, :fecha)")
        .param("id", id).param("nombre", a.nombre()).param("fecha", a.fecha()).update());
    String detalle = cambios.stream().map(x -> x.nuevo() == null ? "Se quitó " + x.anterior() : x.nuevo()).collect(Collectors.joining("; "));
    avisar(c, TipoModificacion.CORRECCION, detalle, postulantes(id));
  }

  /** Las postulaciones de la asignatura quedan anuladas con el mismo motivo. */
  @Transactional
  public void retirar(int id, Retiro d) {
    Publicada p = bloquear(id);
    motivo(d.motivo()).lanzar();
    Oferta o = p.ofertas().stream().filter(x -> x.id() == d.idOferta()).findFirst().orElseThrow(() -> ReglaException.noEncontrado("La asignatura no está en la convocatoria."));
    if (o.estado() != EstadoOferta.ACTIVA) throw ReglaException.conflicto("La asignatura ya se retiró o su concurso ya terminó.");
    retirar(p.convocatoria(), TipoModificacion.RETIRO, d.motivo(), List.of(o));
  }

  /** Anular la convocatoria es retirar todas sus asignaturas; el registro se conserva. */
  @Transactional
  public void anular(int id, Anulacion d) {
    Publicada p = bloquear(id);
    motivo(d.motivo()).lanzar();
    if (p.conConcursoCerrado()) {
      throw ReglaException.conflicto("El concurso de una asignatura ya terminó. Retira solo las que siguen abiertas.");
    }
    retirar(p.convocatoria(), TipoModificacion.ANULACION, d.motivo(), p.ofertas().stream().filter(o -> o.estado() == EstadoOferta.ACTIVA).toList());
  }

  private void retirar(Convocatoria c, TipoModificacion tipo, String motivo, List<Oferta> ofertas) {
    String asignaturas = ofertas.stream().map(Oferta::asignatura).collect(Collectors.joining(", "));
    int modificacion = registrar(c.id(), tipo, motivo, new Cambio(recortar(asignaturas, MOTIVO_MAXIMO), null));
    List<Integer> ids = ofertas.stream().map(Oferta::id).toList();
    List<Integer> afectados = cambioDeEstado.anular(ids, motivo.strip());
    jdbc.sql("UPDATE seleccion.oferta SET estado = 'RETIRADA', id_modificacion_retiro = :modificacion WHERE id_oferta IN (:ids)").param("modificacion", modificacion).param("ids", ids).update();
    jdbc.sql("UPDATE seleccion.convocatoria SET revision = revision + 1 WHERE id_convocatoria = :id").param("id", c.id()).update();
    avisar(c, tipo, asignaturas, afectados);
  }

  private static Errores motivo(String motivo) {
    return new Errores().texto(motivo, MOTIVO_MAXIMO, "motivo", "Escribe el motivo.");
  }

  /**
   * Las postulaciones que se envían a la vez esperan: bloquean las mismas filas y en el mismo orden, primero la asignatura y
   * después la convocatoria.
   */
  private Publicada bloquear(int id) {
    int carrera = UsuarioActual.obligatorio().idCarrera();
    List<Oferta> ofertas = jdbc.sql("""
        SELECT o.id_oferta AS id, a.nombre AS asignatura, o.cupos, o.estado FROM seleccion.oferta o JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN academico.asignatura a USING (id_asignatura)
         WHERE o.id_convocatoria = :id AND c.id_carrera = :carrera ORDER BY o.id_oferta FOR UPDATE OF o""").param("id", id).param("carrera", carrera).query(Oferta.class).list();
    Convocatoria c = jdbc.sql("""
        SELECT c.id_convocatoria AS id, c.nombre, c.estado, c.inscripcion_hasta, c.oposicion_prevista, n.dias_citacion, c.revision FROM seleccion.convocatoria c JOIN normativa.version_normativa n USING (id_version)
         WHERE c.id_convocatoria = :id AND c.id_carrera = :carrera FOR UPDATE OF c""").param("id", id).param("carrera", carrera).query(Convocatoria.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La convocatoria no existe o no puedes verla."));
    if (c.estado().equals("BORRADOR")) throw ReglaException.conflicto("La convocatoria aún es un borrador: edítala directamente.");
    if (!c.estado().equals("PUBLICADA")) throw ReglaException.conflicto("Los resultados ya se publicaron: la convocatoria no admite cambios.");
    if (ofertas.stream().allMatch(o -> o.estado() == EstadoOferta.RETIRADA)) throw ReglaException.conflicto("La convocatoria está anulada.");
    return new Publicada(c, ofertas);
  }

  /** Devuelve el último registro. La base solo admite el cambio si su motivo se registró en la misma transacción. */
  private int registrar(int id, TipoModificacion tipo, String motivo, Cambio... cambios) {
    int ultimo = 0;
    for (Cambio x : cambios) {
      ultimo = jdbc.sql("""
          INSERT INTO seleccion.modificacion_convocatoria (id_convocatoria, tipo, motivo, valor_anterior, valor_nuevo, id_autor)
          VALUES (:id, :tipo, :motivo, :anterior, :nuevo, :autor) RETURNING id_modificacion""").param("id", id).param("tipo", tipo.name()).param("motivo", motivo.strip())
          .param("anterior", x.anterior()).param("nuevo", x.nuevo()).param("autor", UsuarioActual.obligatorio().id()).query(Integer.class).single();
    }
    return ultimo;
  }

  private boolean hayCitaciones(int id) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM seleccion.oposicion JOIN seleccion.postulacion USING (id_postulacion) JOIN seleccion.oferta USING (id_oferta) WHERE id_convocatoria = :id)")
        .param("id", id).query(Boolean.class).single();
  }

  private List<Integer> postulantes(int id) {
    return jdbc.sql("""
        SELECT DISTINCT p.id_estudiante FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta)
         WHERE o.id_convocatoria = :id AND p.estado NOT IN ('DESISTIDA', 'ANULADA', 'NO_ADMITIDA') ORDER BY 1""").param("id", id).query(Integer.class).list();
  }

  /** Un solo evento por cambio, también si no hay postulantes: así queda constancia para quien quiera seguir la convocatoria. */
  private void avisar(Convocatoria c, TipoModificacion tipo, String detalle, List<Integer> destinatarios) {
    bandeja.registrar(Topologia.CONVOCATORIA_MODIFICADA, "seleccion.convocatoria", c.id(), new DatosEvento(c.id(), c.nombre(), tipo, recortar(detalle, DETALLE_MAXIMO), destinatarios));
  }

  private static String recortar(String texto, int maximo) {
    return texto.length() <= maximo ? texto : texto.substring(0, maximo - 1) + "…";
  }

  private static String oposicion(LocalDate fecha) {
    return "Oposición prevista: " + FECHA.format(fecha);
  }

  private static String cupos(Oferta o, int cupos) {
    return "Cupos de " + o.asignatura() + ": " + cupos;
  }

  private static String actividad(Actividad a) {
    return a.nombre() + ": " + FECHA.format(a.fecha());
  }
}
