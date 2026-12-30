package ec.edu.uteq.sgac.ayudantias.seguimiento;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Tramo de un día. Dos seguidos, de 8 a 9 y de 9 a 10, no se cruzan. */
record Horario(LocalDate fecha, LocalTime inicio, LocalTime fin) {
  private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  boolean cruza(Horario otro) {
    return fecha.equals(otro.fecha) && inicio.isBefore(otro.fin) && otro.inicio.isBefore(fin);
  }

  long minutos() {
    return Duration.between(inicio, fin).toMinutes();
  }

  /** De 08:00 a 10:00. */
  String enTexto() {
    return "de " + inicio + " a " + fin;
  }

  static String fecha(LocalDate d) {
    return FECHA.format(d);
  }

  /** 6,5. */
  static String horas(long minutos) {
    return numero(BigDecimal.valueOf(minutos).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP));
  }

  static String numero(BigDecimal n) {
    return n.stripTrailingZeros().toPlainString().replace('.', ',');
  }
}
