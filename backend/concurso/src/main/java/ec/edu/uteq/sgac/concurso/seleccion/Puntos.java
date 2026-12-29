package ec.edu.uteq.sgac.concurso.seleccion;

import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Rango;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Rubro;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Cálculo de los puntos de un rubro. Las tablas y los topes llegan del reglamento; aquí no hay valores propios (RF-021, RF-023). */
final class Puntos {

  private Puntos() {}

  /** Por qué se rechaza un valor, si se rechaza. */
  static Optional<String> rechazo(Rubro r, BigDecimal valor) {
    if (valor == null) return Optional.of("Escribe el valor.");
    if (valor.signum() < 0) return Optional.of("No puede ser menor que 0.");
    if (valor.stripTrailingZeros().scale() > 2) return Optional.of("Usa hasta dos decimales.");
    BigDecimal maximo = switch (r.calculo()) {
      case RANGO, RANGO_ACUMULADO -> r.rangos().stream().map(Rango::hasta).max(Comparator.naturalOrder()).orElseThrow();
      case DIRECTO -> r.puntajeMaximo();
      case POR_UNIDAD -> BigDecimal.ONE;
    };
    return valor.compareTo(maximo) > 0 ? Optional.of("Está fuera de rango: el máximo es " + maximo.stripTrailingZeros().toPlainString().replace('.', ',') + ".") : Optional.empty();
  }

  /** Un valor por debajo de la tabla no da puntos. La suma no pasa del tope del rubro. */
  static BigDecimal de(Rubro r, List<BigDecimal> valores) {
    BigDecimal suma = valores.stream().map(v -> switch (r.calculo()) {
      case RANGO, RANGO_ACUMULADO -> r.rangos().stream().filter(g -> v.compareTo(g.desde()) >= 0 && v.compareTo(g.hasta()) <= 0).map(Rango::puntos).findFirst().orElse(BigDecimal.ZERO);
      case POR_UNIDAD -> v.multiply(r.puntosPorUnidad());
      case DIRECTO -> v;
    }).reduce(BigDecimal.ZERO, BigDecimal::add);
    return suma.min(r.puntajeMaximo()).setScale(2, RoundingMode.HALF_UP);
  }
}
