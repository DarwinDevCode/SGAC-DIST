package ec.edu.uteq.sgac.acceso.catalogos;

import java.util.Locale;

final class Textos {
  private Textos() {}

  static String limpio(String s) {
    return s == null ? "" : s.strip().replaceAll("\\s+", " ");
  }

  static String codigo(String s) {
    return limpio(s).toUpperCase(Locale.ROOT);
  }
}
