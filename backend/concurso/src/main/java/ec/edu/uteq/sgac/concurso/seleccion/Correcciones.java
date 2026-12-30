package ec.edu.uteq.sgac.concurso.seleccion;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.concurso.convocatorias.ConsultaConvocatorias.EstadoOferta;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Estado;
import ec.edu.uteq.sgac.concurso.resoluciones.Resoluciones;
import ec.edu.uteq.sgac.concurso.resoluciones.Resoluciones.Resolucion;
import ec.edu.uteq.sgac.concurso.resultados.Publicacion;
import ec.edu.uteq.sgac.concurso.seleccion.Calificaciones.DatosDeRubro;
import ec.edu.uteq.sgac.concurso.seleccion.Cierre.Desempate;
import ec.edu.uteq.sgac.concurso.seleccion.Cierre.Lugar;
import ec.edu.uteq.sgac.concurso.seleccion.ConsultaSeleccion.Dato;
import ec.edu.uteq.sgac.concurso.seleccion.ConsultaSeleccion.Situacion;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Calculo;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Componente;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Modo;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Rubro;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

/**
 * Corrección de una calificación cuando la asignatura ya se cerró, o de una admisión que la deja sin uno de sus postulantes (CU-30; RF-061, RN-27).
 * Conserva el valor anterior, vuelve a ordenar el concurso y, si los resultados son públicos, avisa a quienes les cambió el suyo.
 */
@Service
public class Correcciones {
  private static final int MOTIVO_MAXIMO = 500;
  private static final int VALOR_MAXIMO = 200;

  /**
   * @param resolucion la que autoriza el cambio; obligatoria si los resultados ya se publicaron
   * @param orden el nuevo orden de mérito que la comisión revisó
   */
  @Schema(name = "CorreccionDeCalificacion")
  public record Pedido(int idComponente, List<DatosDeRubro> rubros, @Schema(nullable = true) String motivo, @Schema(nullable = true) Resolucion resolucion, List<Integer> orden,
      List<Desempate> desempates) {
    public Pedido {
      rubros = rubros == null ? List.of() : rubros;
      orden = orden == null ? List.of() : orden;
      desempates = desempates == null ? List.of() : desempates;
    }
  }

  private record Guardada(int id, BigDecimal puntos) {}

  /** @param idResolucion la que aprobó los resultados, si ya son públicos */
  public record Convocatoria(int id, int idUnidad, boolean publicada, Integer idResolucion) {}

  /** @param ahora nulo si sale del orden de mérito */
  @Schema(name = "CambioDeResultado")
  public record CambioDeResultado(int idPostulacion, String estudiante, String antes, @Schema(nullable = true) String ahora) {}

  private final JdbcClient jdbc;
  private final ConsultaSeleccion consulta;
  private final Calificaciones calificaciones;
  private final Cierre cierre;
  private final Resoluciones resoluciones;
  private final Publicacion publicacion;

  Correcciones(JdbcClient jdbc, ConsultaSeleccion consulta, Calificaciones calificaciones, Cierre cierre, Resoluciones resoluciones, Publicacion publicacion) {
    this.jdbc = jdbc;
    this.consulta = consulta;
    this.calificaciones = calificaciones;
    this.cierre = cierre;
    this.resoluciones = resoluciones;
    this.publicacion = publicacion;
  }

  /** Hace la corrección con las mismas reglas y la deshace: así el orden que se muestra es el que resultará. */
  @Transactional
  public Cierre.Vista previa(int id, Pedido pedido) {
    TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
    Situacion s = bloquear(id);
    Convocatoria c = convocatoria(s.idConvocatoria());
    aplicar(s, pedido, "Vista previa", c.idResolucion());
    return cierre.recalcular(s.idOferta(), null).vista();
  }

  @Transactional
  public void corregir(int id, Pedido pedido) {
    Situacion s = bloquear(id);
    Convocatoria c = convocatoria(s.idConvocatoria());
    var errores = new Errores();
    errores.texto(pedido.motivo(), MOTIVO_MAXIMO, "motivo", "Escribe el motivo de la corrección.");
    if (c.publicada()) Resoluciones.validar(errores, pedido.resolucion());
    errores.lanzar();
    Integer resolucion = autorizar(c, pedido.resolucion());
    String motivo = pedido.motivo().strip();
    aplicar(s, pedido, motivo, resolucion);
    var cambios = cierre.recalcular(s.idOferta(), new Cierre.Pedido(pedido.orden(), pedido.desempates())).cambios();
    registrar(cambios, motivo, resolucion);
    if (c.publicada() && !cambios.isEmpty()) publicacion.corregir(s.idConvocatoria(), cambios.keySet());
  }

  /**
   * Saca de un concurso cerrado a quien deja de estar admitido y vuelve a ordenar a los demás, que conservan sus empates resueltos.
   * Quien llama ya bloqueó la asignatura y registró por qué; el cambio de estado lo hace él.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public List<CambioDeResultado> excluir(int id, int idOferta, Convocatoria c, String motivo, Integer resolucion) {
    record Nombre(int id, String estudiante) {}
    Map<Integer, String> nombres = jdbc.sql("SELECT p.id_postulacion AS id, u.nombres || ' ' || u.apellidos AS estudiante FROM seleccion.postulacion p JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante WHERE p.id_oferta = :id")
        .param("id", idOferta).query(Nombre.class).stream().collect(Collectors.toMap(Nombre::id, Nombre::estudiante));
    String antes = texto(cierre.lugar(id));
    registrar(id, "RESULTADO", "Orden de mérito", antes, "Fuera del concurso", motivo, resolucion);
    var cambios = cierre.excluir(idOferta, id);
    registrar(cambios, motivo, resolucion);
    // También si a nadie más le cambió el puesto: quien designa debe saber que esta persona ya no cuenta
    if (c.publicada()) publicacion.corregir(c.id(), cambios.keySet());
    List<CambioDeResultado> todos = new ArrayList<>(List.of(new CambioDeResultado(id, nombres.get(id), antes, null)));
    cambios.forEach((x, l) -> todos.add(new CambioDeResultado(x, nombres.get(x), texto(l.getFirst()), texto(l.getLast()))));
    return todos;
  }

  /** Devuelve la resolución que respalda el cambio; nula mientras los resultados no sean públicos (RN-27). */
  @Transactional(propagation = Propagation.MANDATORY)
  public Integer autorizar(Convocatoria c, Resolucion r) {
    return c.publicada() ? resoluciones.registrar(c.idUnidad(), r, null) : null;
  }

  /** Bloquea en el mismo orden que el cierre: primero la asignatura, después sus postulaciones. */
  private Situacion bloquear(int id) {
    Situacion s = consulta.situacion(id, false);
    boolean cerrada = jdbc.sql("SELECT estado IN ('CONSOLIDADA', 'DESIERTA') FROM seleccion.oferta WHERE id_oferta = :id FOR UPDATE").param("id", s.idOferta()).query(Boolean.class).single();
    if (!cerrada || s.estadoOferta() == EstadoOferta.ACTIVA) throw ReglaException.conflicto("La calificación de esta asignatura no está cerrada: cámbiala directamente.");
    jdbc.sql("SELECT id_postulacion FROM seleccion.postulacion WHERE id_oferta = :id ORDER BY id_postulacion FOR UPDATE").param("id", s.idOferta()).query(Integer.class).list();
    if (!ConsultaSeleccion.cerrada(s)) throw ReglaException.conflicto("La postulación no llegó al orden de mérito.");
    return s;
  }

  /** El bloqueo impide que se publiquen los resultados a mitad de la corrección. */
  @Transactional(propagation = Propagation.MANDATORY)
  public Convocatoria convocatoria(int id) {
    return jdbc.sql("""
        SELECT c.id_convocatoria AS id, k.id_unidad, c.estado = 'RESULTADOS_PUBLICADOS' AS publicada, c.id_resolucion_resultados AS id_resolucion FROM seleccion.convocatoria c JOIN academico.carrera k USING (id_carrera)
         WHERE c.id_convocatoria = :id FOR SHARE OF c""").param("id", id).query(Convocatoria.class).single();
  }

  private void aplicar(Situacion s, Pedido pedido, String motivo, Integer resolucion) {
    Componente c = calificaciones.componente(s, pedido.idComponente());
    var errores = new Errores();
    Map<Integer, List<Dato>> nuevos = calificaciones.validar(errores, s, c, pedido.rubros());
    errores.lanzar();
    boolean cambio = false;
    for (Rubro r : c.rubros()) {
      Guardada g = guardada(s, c, r).orElseThrow(() -> ReglaException.conflicto("Solo puedes corregir la calificación de tu cargo."));
      List<Dato> datos = nuevos.get(r.id());
      String antes = texto(r, g.puntos(), datos(g.id()));
      String ahora = texto(r, Puntos.de(r, datos.stream().map(Dato::valor).toList()), datos);
      if (antes.equals(ahora)) continue;
      cambio = true;
      // Va primero: la base solo admite el cambio si la corrección ya está registrada (RN-27)
      registrar(s.id(), "CALIFICACION", c.nombre() + ": " + r.nombre(), antes, ahora, motivo, resolucion);
      calificaciones.guardar(s, c, r, datos);
    }
    if (!cambio) throw ReglaException.conflicto("La calificación es la misma: no hay nada que corregir.");
  }

  private Optional<Guardada> guardada(Situacion s, Componente c, Rubro r) {
    return jdbc.sql("SELECT id_calificacion AS id, puntos FROM seleccion.calificacion WHERE id_postulacion = :id AND id_rubro = :rubro" + (c.modo() == Modo.PROMEDIO ? " AND " + ConsultaSeleccion.MISMO_CARGO : ""))
        .param("id", s.id()).param("rubro", r.id()).param("integrante", s.idIntegrante()).query(Guardada.class).optional();
  }

  private List<Dato> datos(int idCalificacion) {
    return jdbc.sql("SELECT descripcion, valor, id_documento FROM seleccion.dato_calificacion WHERE id_calificacion = :id ORDER BY orden").param("id", idCalificacion).query(Dato.class).list();
  }

  private void registrar(Map<Integer, List<Lugar>> cambios, String motivo, Integer resolucion) {
    cambios.forEach((postulacion, l) -> registrar(postulacion, "RESULTADO", "Orden de mérito", texto(l.getFirst()), texto(l.getLast()), motivo, resolucion));
  }

  /** La base solo admite un cambio en lo que ya se cerró si su corrección está registrada en la misma transacción. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void registrar(int postulacion, String objeto, String detalle, String anterior, String nuevo, String motivo, Integer resolucion) {
    jdbc.sql("""
        INSERT INTO seleccion.correccion (id_postulacion, objeto, detalle, valor_anterior, valor_nuevo, motivo, id_resolucion, id_autor)
        VALUES (:postulacion, :objeto, :detalle, :anterior, :nuevo, :motivo, :resolucion, :autor)""")
        .param("postulacion", postulacion).param("objeto", objeto).param("detalle", recortar(detalle)).param("anterior", recortar(anterior)).param("nuevo", recortar(nuevo))
        .param("motivo", motivo).param("resolucion", resolucion).param("autor", ConsultaSeleccion.usuario()).update();
  }

  /** Los puntos y de dónde salen: «10 puntos (9,5)». */
  private static String texto(Rubro r, BigDecimal puntos, List<Dato> datos) {
    String total = numero(puntos) + (puntos.compareTo(BigDecimal.ONE) == 0 ? " punto" : " puntos");
    if (r.calculo() == Calculo.DIRECTO || datos.isEmpty()) return total;
    return total + datos.stream().map(d -> r.calculo() == Calculo.POR_UNIDAD ? d.descripcion() : numero(d.valor())).collect(Collectors.joining("; ", " (", ")"));
  }

  private static String texto(Lugar l) {
    String resultado = l.estado() == Estado.GANADORA ? "ganador" : l.estado() == Estado.NO_GANADORA ? "no ganador" : "desierto";
    return "Puesto %d, %s puntos, %s".formatted(l.posicion(), numero(l.total()), resultado);
  }

  private static String numero(BigDecimal n) {
    return n.stripTrailingZeros().toPlainString().replace('.', ',');
  }

  private static String recortar(String texto) {
    return texto.length() <= VALOR_MAXIMO ? texto : texto.substring(0, VALOR_MAXIMO - 1) + "…";
  }
}
