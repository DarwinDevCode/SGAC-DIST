package ec.edu.uteq.sgac.concurso.seleccion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Orden de mérito de una asignatura (RF-024, RN-09, RN-10). Los criterios de desempate llegan del reglamento. */
final class OrdenDeMerito {

  /** @param puntajes por componente */
  record Calificado(int id, Map<Integer, BigDecimal> puntajes) {
    BigDecimal total() {
      return puntajes.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
  }

  /** @param idComponente el que decide; nulo si lo aplica la comisión */
  record Criterio(int id, Integer idComponente) {}

  /** @param idCriterio el que resolvió el empate; nulo si no hubo empate o aún no se resuelve */
  record Puesto(int id, BigDecimal total, Integer idCriterio) {}

  /** @param empates grupos que ningún criterio con componente separó, solo entre quienes alcanzan el mínimo */
  record Orden(List<Puesto> puestos, List<List<Integer>> empates) {}

  private OrdenDeMerito() {}

  /** @param calificados en orden de inscripción, que es el que se conserva entre empatados sin resolver */
  static Orden calcular(List<Calificado> calificados, BigDecimal minimo, List<Criterio> criterios) {
    List<Criterio> automaticos = criterios.stream().filter(c -> c.idComponente() != null).toList();
    List<Puesto> puestos = new ArrayList<>();
    List<List<Integer>> empates = new ArrayList<>();
    for (List<Calificado> iguales : porPuntaje(calificados, Calificado::total)) {
      Map<Integer, Integer> decididos = new HashMap<>();
      List<List<Calificado>> grupos = separar(iguales, automaticos, decididos);
      BigDecimal total = iguales.getFirst().total();
      if (total.compareTo(minimo) >= 0) grupos.stream().filter(g -> g.size() > 1).forEach(g -> empates.add(g.stream().map(Calificado::id).toList()));
      grupos.stream().flatMap(Collection::stream).forEach(c -> puestos.add(new Puesto(c.id(), total, decididos.get(c.id()))));
    }
    return new Orden(List.copyOf(puestos), List.copyOf(empates));
  }

  /** Aplica los criterios uno a uno; anota en cada persona el último que la separó de otra con el mismo total. */
  private static List<List<Calificado>> separar(List<Calificado> iguales, List<Criterio> criterios, Map<Integer, Integer> decididos) {
    List<List<Calificado>> grupos = List.of(iguales);
    for (Criterio c : criterios) {
      List<List<Calificado>> siguientes = new ArrayList<>();
      for (List<Calificado> g : grupos) {
        List<List<Calificado>> partes = porPuntaje(g, x -> x.puntajes().get(c.idComponente()));
        if (partes.size() > 1) g.forEach(x -> decididos.put(x.id(), c.id()));
        siguientes.addAll(partes);
      }
      grupos = siguientes;
    }
    return grupos;
  }

  private static List<List<Calificado>> porPuntaje(List<Calificado> todos, Function<Calificado, BigDecimal> puntaje) {
    Map<BigDecimal, List<Calificado>> grupos = new LinkedHashMap<>();
    todos.stream().sorted(Comparator.comparing(puntaje).reversed()).forEach(c -> grupos.computeIfAbsent(puntaje.apply(c).setScale(2, RoundingMode.HALF_UP), x -> new ArrayList<>()).add(c));
    return List.copyOf(grupos.values());
  }
}
