package ec.edu.uteq.sgac.concurso.seleccion;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.concurso.actas.Actas;
import ec.edu.uteq.sgac.concurso.convocatorias.ConsultaConvocatorias.EstadoOferta;
import ec.edu.uteq.sgac.concurso.postulaciones.CambioDeEstado;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Estado;
import ec.edu.uteq.sgac.concurso.seleccion.ConsultaSeleccion.Puntaje;
import ec.edu.uteq.sgac.concurso.seleccion.OrdenDeMerito.Calificado;
import ec.edu.uteq.sgac.concurso.seleccion.OrdenDeMerito.Orden;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Cierre de la calificación de una asignatura: orden de mérito, desempates y ganadores (CU-27; RF-024). */
@Service
public class Cierre {

  /**
   * @param impedimentos lo que falta para cerrar; mientras haya alguno no se muestra el orden
   * @param empates grupos que debe ordenar la comisión
   * @param criterios los que puede aplicar la comisión
   */
  @Schema(name = "OrdenDeMerito")
  public record Vista(EstadoOferta estado, List<String> impedimentos, List<Puesto> puestos, List<List<Integer>> empates, List<Criterio> criterios) {}

  /** @param criterio el que resolvió un empate de puntaje */
  @Schema(name = "PuestoDeMerito")
  public record Puesto(int posicion, int idPostulacion, String estudiante, List<Puntaje> puntajes, BigDecimal total, Estado resultado, @Schema(nullable = true) String criterio) {}

  @Schema(name = "CriterioDeDesempate")
  public record Criterio(int id, String descripcion) {}

  /**
   * @param orden todas las postulaciones, del primer puesto al último, con los empates ya resueltos
   * @param desempates el criterio que aplicó la comisión en cada empate
   */
  @Schema(name = "CierreDeAsignatura")
  public record Pedido(List<Integer> orden, List<Desempate> desempates) {
    public Pedido {
      orden = orden == null ? List.of() : orden;
      desempates = desempates == null ? List.of() : desempates;
    }
  }

  /** @param idPostulacion cualquiera de las empatadas */
  @Schema(name = "Desempate")
  public record Desempate(int idPostulacion, int idCriterio) {}

  private record Candidato(int id, String estudiante, Estado estado) {}

  private record FilaCriterio(int id, String descripcion, Integer idComponente) {}

  private final JdbcClient jdbc;
  private final ConsultaSeleccion consulta;
  private final CambioDeEstado cambio;
  private final Actas actas;

  Cierre(JdbcClient jdbc, ConsultaSeleccion consulta, CambioDeEstado cambio, Actas actas) {
    this.jdbc = jdbc;
    this.consulta = consulta;
    this.cambio = cambio;
    this.actas = actas;
  }

  @Transactional(readOnly = true)
  public Vista consultar(int idOferta) {
    var o = consulta.oferta(idOferta);
    if (o.estado() != EstadoOferta.ACTIVA) return new Vista(o.estado(), List.of(), cerrados(idOferta), List.of(), List.of());
    List<Candidato> candidatos = candidatos(idOferta);
    var puntajes = consulta.puntajes(candidatos.stream().map(Candidato::id).toList());
    List<String> impedimentos = impedimentos(o, candidatos, puntajes);
    if (!impedimentos.isEmpty()) return new Vista(o.estado(), impedimentos, List.of(), List.of(), List.of());
    List<FilaCriterio> criterios = criterios(o.id());
    return vista(o, candidatos, puntajes, ordenar(candidatos, puntajes, o.puntajeMinimo(), criterios), criterios);
  }

  /** Después ya no se califica. El resultado se conoce cuando se publica, no aquí (RF-026). */
  @Transactional
  public void cerrar(int idOferta, Pedido pedido) {
    var o = consulta.oferta(idOferta);
    // Bloquea la asignatura y luego sus postulaciones: espera a quien esté calificando y deja fuera a quien llegue después
    boolean activa = jdbc.sql("SELECT estado = 'ACTIVA' FROM seleccion.oferta WHERE id_oferta = :id FOR UPDATE").param("id", idOferta).query(Boolean.class).single();
    if (!activa) throw ReglaException.conflicto("La calificación de esta asignatura ya se cerró.");
    jdbc.sql("SELECT id_postulacion FROM seleccion.postulacion WHERE id_oferta = :id ORDER BY id_postulacion FOR UPDATE").param("id", idOferta).query(Integer.class).list();
    List<Candidato> candidatos = candidatos(idOferta);
    var puntajes = consulta.puntajes(candidatos.stream().map(Candidato::id).toList());
    List<String> impedimentos = impedimentos(o, candidatos, puntajes);
    if (!impedimentos.isEmpty()) throw ReglaException.conflicto(String.join(" ", impedimentos));
    List<FilaCriterio> criterios = criterios(idOferta);
    Orden orden = ordenar(candidatos, puntajes, o.puntajeMinimo(), criterios);
    Map<Integer, Integer> elegidos = desempatar(pedido, orden, criterios);
    if (!coincide(pedido.orden(), orden)) throw ReglaException.conflicto("Las calificaciones cambiaron. Revisa de nuevo el orden antes de cerrar.");
    Map<Integer, OrdenDeMerito.Puesto> porId = orden.puestos().stream().collect(Collectors.toMap(OrdenDeMerito.Puesto::id, p -> p));
    boolean desierta = true;
    for (int i = 0; i < pedido.orden().size(); i++) {
      var p = porId.get(pedido.orden().get(i));
      Estado resultado = resultado(i + 1, p.total(), orden, o);
      desierta &= resultado != Estado.GANADORA;
      jdbc.sql("INSERT INTO seleccion.resultado (id_postulacion, puntaje_total, posicion, id_criterio) VALUES (:id, :total, :posicion, :criterio)")
          .param("id", p.id()).param("total", p.total()).param("posicion", i + 1).param("criterio", elegidos.getOrDefault(p.id(), p.idCriterio())).update();
      cambio.consolidar(p.id(), resultado);
    }
    jdbc.sql("UPDATE seleccion.oferta SET estado = :estado, consolidada_en = now(), id_consolidada_por = :usuario WHERE id_oferta = :id")
        .param("estado", (desierta ? EstadoOferta.DESIERTA : EstadoOferta.CONSOLIDADA).name()).param("usuario", ConsultaSeleccion.usuario()).param("id", idOferta).update();
    actas.pedir(idOferta);
  }

  /** Lo que tenía o tiene una postulación en el orden de mérito. */
  record Lugar(Estado estado, BigDecimal total, int posicion) {}

  /** @param cambios de cada postulación afectada, su lugar anterior y el nuevo */
  record Recalculo(Vista vista, Map<Integer, List<Lugar>> cambios) {}

  /**
   * Vuelve a ordenar una asignatura cerrada después de una corrección (RF-061). Quien llama ya la bloqueó y registró la corrección.
   *
   * @param pedido nulo para calcular el orden sin guardarlo
   */
  @Transactional(propagation = Propagation.MANDATORY)
  Recalculo recalcular(int idOferta, Pedido pedido) {
    return recalcular(consulta.oferta(idOferta), pedido);
  }

  /** Vuelve a ordenar sin una de las postulaciones. Los demás puntajes no cambian: se conserva el orden, con los empates que la comisión ya resolvió. */
  @Transactional(propagation = Propagation.MANDATORY)
  Map<Integer, List<Lugar>> excluir(int idOferta, int excluida) {
    record Fila(int id, Integer idCriterio) {}
    jdbc.sql("DELETE FROM seleccion.resultado WHERE id_postulacion = :id").param("id", excluida).update();
    List<Fila> resto = jdbc.sql("SELECT id_postulacion AS id, id_criterio FROM seleccion.resultado JOIN seleccion.postulacion USING (id_postulacion) WHERE id_oferta = :id ORDER BY posicion")
        .param("id", idOferta).query(Fila.class).list();
    return recalcular(consulta.ofertaSinComprobar(idOferta), new Pedido(resto.stream().map(Fila::id).toList(),
        resto.stream().filter(f -> f.idCriterio() != null).map(f -> new Desempate(f.id(), f.idCriterio())).toList())).cambios();
  }

  Lugar lugar(int idPostulacion) {
    return jdbc.sql("SELECT p.estado, r.puntaje_total AS total, r.posicion FROM seleccion.resultado r JOIN seleccion.postulacion p USING (id_postulacion) WHERE r.id_postulacion = :id")
        .param("id", idPostulacion).query(Lugar.class).single();
  }

  private Recalculo recalcular(ConsultaSeleccion.Oferta o, Pedido pedido) {
    int idOferta = o.id();
    List<Candidato> candidatos = jdbc.sql("""
        SELECT p.id_postulacion AS id, u.apellidos || ' ' || u.nombres AS estudiante, p.estado FROM seleccion.postulacion p JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante
          JOIN seleccion.resultado r USING (id_postulacion) WHERE p.id_oferta = :id ORDER BY p.enviada_en, p.id_postulacion""").param("id", idOferta).query(Candidato.class).list();
    List<FilaCriterio> criterios = criterios(idOferta);
    var puntajes = consulta.puntajes(candidatos.stream().map(Candidato::id).toList());
    Orden orden = ordenar(candidatos, puntajes, o.puntajeMinimo(), criterios);
    if (pedido == null) return new Recalculo(vista(o, candidatos, puntajes, orden, criterios), Map.of());
    Map<Integer, Integer> elegidos = desempatar(pedido, orden, criterios);
    if (!coincide(pedido.orden(), orden)) throw ReglaException.conflicto("El orden de mérito cambió. Revísalo de nuevo antes de corregir.");
    Map<Integer, OrdenDeMerito.Puesto> porId = orden.puestos().stream().collect(Collectors.toMap(OrdenDeMerito.Puesto::id, p -> p));
    Map<Integer, List<Lugar>> cambios = new LinkedHashMap<>();
    boolean desierta = true;
    for (int i = 0; i < pedido.orden().size(); i++) {
      var p = porId.get(pedido.orden().get(i));
      Lugar anterior = lugar(p.id());
      Lugar nuevo = new Lugar(resultado(i + 1, p.total(), orden, o), p.total(), i + 1);
      desierta &= nuevo.estado() != Estado.GANADORA;
      jdbc.sql("UPDATE seleccion.resultado SET puntaje_total = :total, posicion = :posicion, id_criterio = :criterio WHERE id_postulacion = :id")
          .param("id", p.id()).param("total", nuevo.total()).param("posicion", nuevo.posicion()).param("criterio", elegidos.getOrDefault(p.id(), p.idCriterio())).update();
      if (anterior.estado() == nuevo.estado() && anterior.posicion() == nuevo.posicion() && anterior.total().compareTo(nuevo.total()) == 0) continue;
      if (anterior.estado() != nuevo.estado()) cambio.corregir(p.id(), nuevo.estado());
      cambios.put(p.id(), List.of(anterior, nuevo));
    }
    jdbc.sql("UPDATE seleccion.oferta SET estado = :estado WHERE id_oferta = :id AND estado <> :estado").param("estado", (desierta ? EstadoOferta.DESIERTA : EstadoOferta.CONSOLIDADA).name())
        .param("id", idOferta).update();
    actas.pedir(idOferta);
    return new Recalculo(null, cambios);
  }

  private static Vista vista(ConsultaSeleccion.Oferta o, List<Candidato> candidatos, Map<Integer, Map<Integer, Puntaje>> puntajes, Orden orden, List<FilaCriterio> criterios) {
    Map<Integer, String> nombres = candidatos.stream().collect(Collectors.toMap(Candidato::id, Candidato::estudiante));
    Map<Integer, String> descripciones = criterios.stream().collect(Collectors.toMap(FilaCriterio::id, FilaCriterio::descripcion));
    List<Puesto> puestos = new ArrayList<>();
    for (var p : orden.puestos()) {
      int posicion = puestos.size() + 1;
      puestos.add(new Puesto(posicion, p.id(), nombres.get(p.id()), o.componentes().stream().map(c -> puntajes.get(p.id()).get(c.id())).toList(), p.total(),
          resultado(posicion, p.total(), orden, o), p.idCriterio() == null ? null : descripciones.get(p.idCriterio())));
    }
    return new Vista(o.estado(), List.of(), puestos, orden.empates(), criterios.stream().filter(c -> c.idComponente() == null).map(c -> new Criterio(c.id(), c.descripcion())).toList());
  }

  /** El criterio que la comisión aplicó a cada persona de un empate. */
  private static Map<Integer, Integer> desempatar(Pedido pedido, Orden orden, List<FilaCriterio> criterios) {
    var validos = criterios.stream().filter(c -> c.idComponente() == null).map(FilaCriterio::id).toList();
    Map<Integer, Integer> elegidos = new HashMap<>();
    var errores = new Errores();
    for (int i = 0; i < orden.empates().size(); i++) {
      List<Integer> empate = orden.empates().get(i);
      var criterio = pedido.desempates().stream().filter(d -> empate.contains(d.idPostulacion()) && validos.contains(d.idCriterio())).map(Desempate::idCriterio).findFirst();
      errores.si(criterio.isEmpty(), "desempates[" + i + "]", "Elige el criterio con el que se resolvió el empate.");
      criterio.ifPresent(c -> empate.forEach(id -> elegidos.put(id, c)));
    }
    errores.lanzar();
    return elegidos;
  }

  /** Solo pueden cambiar de lugar entre sí quienes están en un mismo empate. */
  private static boolean coincide(List<Integer> pedido, Orden orden) {
    List<Integer> calculado = orden.puestos().stream().map(OrdenDeMerito.Puesto::id).toList();
    if (pedido.size() != calculado.size() || new HashSet<>(pedido).size() != pedido.size()) return false;
    Map<Integer, List<Integer>> grupos = new HashMap<>();
    orden.empates().forEach(e -> e.forEach(id -> grupos.put(id, e)));
    for (int i = 0; i < pedido.size(); i++) {
      int esperado = calculado.get(i);
      if (!grupos.getOrDefault(esperado, List.of(esperado)).contains(pedido.get(i))) return false;
    }
    return true;
  }

  private static Estado resultado(int posicion, BigDecimal total, Orden orden, ConsultaSeleccion.Oferta o) {
    if (orden.puestos().getFirst().total().compareTo(o.puntajeMinimo()) < 0) return Estado.DESIERTA;
    return posicion <= o.cupos() && total.compareTo(o.puntajeMinimo()) >= 0 ? Estado.GANADORA : Estado.NO_GANADORA;
  }

  private static Orden ordenar(List<Candidato> candidatos, Map<Integer, Map<Integer, Puntaje>> puntajes, BigDecimal minimo, List<FilaCriterio> criterios) {
    return OrdenDeMerito.calcular(candidatos.stream().map(c -> new Calificado(c.id(), puntajes.get(c.id()).values().stream().collect(Collectors.toMap(Puntaje::idComponente, Puntaje::puntaje)))).toList(),
        minimo, criterios.stream().map(c -> new OrdenDeMerito.Criterio(c.id(), c.idComponente())).toList());
  }

  private List<String> impedimentos(ConsultaSeleccion.Oferta o, List<Candidato> candidatos, Map<Integer, Map<Integer, Puntaje>> puntajes) {
    List<String> faltan = new ArrayList<>();
    if (!o.inscripcionCerrada()) faltan.add("La inscripción sigue abierta.");
    if (!o.faltantes().isEmpty()) faltan.add("La comisión no está completa.");
    long sinRevisar = candidatos.stream().filter(c -> c.estado() == Estado.ENVIADA).count();
    if (sinRevisar > 0) faltan.add(sinRevisar == 1 ? "Hay 1 postulación sin revisar." : "Hay " + sinRevisar + " postulaciones sin revisar.");
    for (var c : o.componentes()) {
      long sinCalificar = candidatos.stream().filter(x -> x.estado() == Estado.ADMITIDA && !ConsultaSeleccion.puntaje(puntajes, x.id(), c.id()).completo()).count();
      if (sinCalificar > 0) faltan.add("%s: falta completar la calificación de %d %s.".formatted(c.nombre(), sinCalificar, sinCalificar == 1 ? "postulante" : "postulantes"));
    }
    return faltan;
  }

  /** En orden de inscripción, sin quienes desistieron, no fueron admitidos o no se presentaron. */
  private List<Candidato> candidatos(int idOferta) {
    return jdbc.sql("""
        SELECT p.id_postulacion AS id, u.apellidos || ' ' || u.nombres AS estudiante, p.estado FROM seleccion.postulacion p JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante
         WHERE p.id_oferta = :id AND p.estado IN ('ENVIADA', 'ADMITIDA') ORDER BY p.enviada_en, p.id_postulacion""").param("id", idOferta).query(Candidato.class).list();
  }

  private List<FilaCriterio> criterios(int idOferta) {
    return jdbc.sql("""
        SELECT d.id_criterio AS id, d.descripcion, d.id_componente FROM normativa.criterio_desempate d JOIN seleccion.convocatoria c USING (id_version) JOIN seleccion.oferta o USING (id_convocatoria)
         WHERE o.id_oferta = :id ORDER BY d.orden""").param("id", idOferta).query(FilaCriterio.class).list();
  }

  private List<Puesto> cerrados(int idOferta) {
    record Fila(int posicion, int id, String estudiante, BigDecimal total, Estado estado, String criterio) {}
    List<Fila> filas = jdbc.sql("""
        SELECT r.posicion, p.id_postulacion AS id, u.apellidos || ' ' || u.nombres AS estudiante, r.puntaje_total AS total, p.estado, d.descripcion AS criterio
          FROM seleccion.resultado r JOIN seleccion.postulacion p USING (id_postulacion) JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante
          LEFT JOIN normativa.criterio_desempate d USING (id_criterio) WHERE p.id_oferta = :id ORDER BY r.posicion""").param("id", idOferta).query(Fila.class).list();
    var componentes = consulta.oferta(idOferta).componentes();
    var puntajes = consulta.puntajes(filas.stream().map(Fila::id).toList());
    return filas.stream().map(f -> new Puesto(f.posicion(), f.id(), f.estudiante(), componentes.stream().map(c -> ConsultaSeleccion.puntaje(puntajes, f.id(), c.id())).toList(),
        f.total(), f.estado(), f.criterio())).toList();
  }
}
