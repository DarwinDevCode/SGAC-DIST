package ec.edu.uteq.sgac.concurso.seleccion;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Calculo;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Rango;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Rubro;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Puntos resueltos a mano con las tablas del Art. 16 (RF-021). */
class PuntosTest {
  private static final Rubro NOTA = rubro(Calculo.RANGO, "10", null, rango("9.50", "10.00", "10"), rango("9.00", "9.49", "9"), rango("8.50", "8.99", "8"), rango("8.00", "8.49", "7"), rango("7.10", "7.99", "5"));
  private static final Rubro PROMEDIOS = rubro(Calculo.RANGO_ACUMULADO, "4", null, rango("9.50", "10.00", "1.00"), rango("9.00", "9.49", "0.75"), rango("8.50", "8.99", "0.50"), rango("8.00", "8.49", "0.25"), rango("7.10", "7.99", "0.10"));
  private static final Rubro COLABORACION = rubro(Calculo.POR_UNIDAD, "4", "2");

  @ParameterizedTest(name = "{0} da {1}")
  @CsvSource({"10,10.00", "9.50,10.00", "9.49,9.00", "9.00,9.00", "8.99,8.00", "8.50,8.00", "8.49,7.00", "8.00,7.00", "7.99,5.00", "7.10,5.00", "7.09,0.00", "0,0.00"})
  @DisplayName("Calificación de la asignatura, en los límites de cada rango")
  void nota(String valor, String puntos) {
    assertThat(Puntos.de(NOTA, valores(valor))).isEqualTo(puntos);
  }

  @Test
  @DisplayName("Los promedios de los semestres se suman hasta el tope de 4")
  void promedios() {
    assertThat(Puntos.de(PROMEDIOS, valores("9.50", "8.70", "7.10", "6.00"))).isEqualTo("1.60");
    assertThat(Puntos.de(PROMEDIOS, valores("9.75", "9.50", "10", "9.60", "9.20"))).isEqualTo("4.00");
  }

  @Test
  @DisplayName("Dos puntos por cada semestre de colaboración, hasta 4")
  void unidades() {
    assertThat(Puntos.de(COLABORACION, List.of())).isEqualTo("0.00");
    assertThat(Puntos.de(COLABORACION, valores("1"))).isEqualTo("2.00");
    assertThat(Puntos.de(COLABORACION, valores("1", "1", "1"))).isEqualTo("4.00");
  }

  @Test
  @DisplayName("Rechaza lo que está fuera de rango y lo que tiene más de dos decimales")
  void rechazos() {
    assertThat(Puntos.rechazo(NOTA, new BigDecimal("10.01"))).hasValue("Está fuera de rango: el máximo es 10.");
    assertThat(Puntos.rechazo(NOTA, new BigDecimal("-1"))).isPresent();
    assertThat(Puntos.rechazo(NOTA, new BigDecimal("9.495"))).hasValue("Usa hasta dos decimales.");
    assertThat(Puntos.rechazo(NOTA, null)).isPresent();
    assertThat(Puntos.rechazo(NOTA, new BigDecimal("9.500"))).isEmpty();
    assertThat(Puntos.rechazo(rubro(Calculo.DIRECTO, "4", null), new BigDecimal("4.5"))).hasValue("Está fuera de rango: el máximo es 4.");
  }

  private static List<BigDecimal> valores(String... v) {
    return Stream.of(v).map(BigDecimal::new).toList();
  }

  private static Rango rango(String desde, String hasta, String puntos) {
    return new Rango(new BigDecimal(desde), new BigDecimal(hasta), new BigDecimal(puntos));
  }

  private static Rubro rubro(Calculo calculo, String maximo, String porUnidad, Rango... rangos) {
    return new Rubro(1, "Rubro", calculo, new BigDecimal(maximo), porUnidad == null ? null : new BigDecimal(porUnidad), null, List.of(rangos));
  }
}
