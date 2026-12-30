package ec.edu.uteq.sgac.ayudantias.cierre;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Fechas como se leen en los mensajes y en el certificado. */
final class Fechas {
  static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final DateTimeFormatter EN_LETRAS = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu", Locale.of("es", "EC"));
  private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");

  private Fechas() {}

  static String entre(LocalDate desde, LocalDate hasta) {
    return desde.equals(hasta) ? "Debe ser el " + DIA.format(desde) + "." : "Debe estar entre el " + DIA.format(desde) + " y el " + DIA.format(hasta) + ".";
  }

  static String enLetras(LocalDate fecha) {
    return EN_LETRAS.format(fecha);
  }

  static LocalDate local(OffsetDateTime momento) {
    return momento.atZoneSameInstant(ZONA).toLocalDate();
  }
}
