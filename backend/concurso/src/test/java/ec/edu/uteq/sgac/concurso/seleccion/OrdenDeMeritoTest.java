package ec.edu.uteq.sgac.concurso.seleccion;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.concurso.seleccion.OrdenDeMerito.Calificado;
import ec.edu.uteq.sgac.concurso.seleccion.OrdenDeMerito.Criterio;
import ec.edu.uteq.sgac.concurso.seleccion.OrdenDeMerito.Orden;
import ec.edu.uteq.sgac.concurso.seleccion.OrdenDeMerito.Puesto;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Órdenes de mérito resueltos a mano (RF-024, RN-10). Componente 1: méritos; componente 2: oposición. */
class OrdenDeMeritoTest {
  private static final Criterio MAYOR_OPOSICION = new Criterio(1, 2);
  private static final Criterio COMISION = new Criterio(2, null);

  @Test
  @DisplayName("Sin empates, de mayor a menor puntaje")
  void sinEmpates() {
    Orden o = calcular(persona(1, "14.60", "16.57"), persona(2, "14.60", "18.00"), persona(3, "9.00", "10.00"));
    assertThat(o.puestos()).extracting(Puesto::id).containsExactly(2, 1, 3);
    assertThat(o.puestos().getFirst().total()).isEqualByComparingTo("32.60");
    assertThat(o.puestos()).extracting(Puesto::idCriterio).containsOnlyNulls();
    assertThat(o.empates()).isEmpty();
  }

  @Test
  @DisplayName("Con el mismo total va primero quien tiene más en la oposición, y consta el criterio")
  void porOposicion() {
    Orden o = calcular(persona(1, "15", "15"), persona(2, "12", "18"), persona(3, "14.00", "17.00"));
    assertThat(o.puestos()).extracting(Puesto::id).containsExactly(3, 2, 1);
    assertThat(o.puestos()).extracting(Puesto::idCriterio).containsExactly(null, 1, 1);
    assertThat(o.empates()).isEmpty();
  }

  @Test
  @DisplayName("Si la oposición también es igual, decide la comisión")
  void persiste() {
    Orden o = calcular(persona(1, "12", "18"), persona(2, "14", "16"), persona(3, "12", "18"));
    assertThat(o.puestos()).extracting(Puesto::id).containsExactly(1, 3, 2);
    assertThat(o.empates()).containsExactly(List.of(1, 3));
    assertThat(o.puestos()).extracting(Puesto::idCriterio).as("la oposición sí separó a la segunda").containsExactly(1, 1, 1);
  }

  @Test
  @DisplayName("Un empate por debajo del mínimo no necesita resolverse: sigue el orden de inscripción")
  void bajoElMinimo() {
    Orden o = calcular(persona(5, "10", "10"), persona(4, "10", "10"), persona(9, "20", "20"));
    assertThat(o.puestos()).extracting(Puesto::id).containsExactly(9, 5, 4);
    assertThat(o.empates()).isEmpty();
  }

  private static Orden calcular(Calificado... c) {
    return OrdenDeMerito.calcular(List.of(c), new BigDecimal("25"), List.of(MAYOR_OPOSICION, COMISION));
  }

  private static Calificado persona(int id, String meritos, String oposicion) {
    return new Calificado(id, Map.of(1, new BigDecimal(meritos), 2, new BigDecimal(oposicion)));
  }
}
