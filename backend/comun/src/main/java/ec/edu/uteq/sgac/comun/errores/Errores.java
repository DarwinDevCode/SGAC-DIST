package ec.edu.uteq.sgac.comun.errores;

import java.util.LinkedHashMap;
import java.util.Map;

/** Reúne los errores de un formulario para informarlos todos a la vez. Conserva el primero de cada campo. */
public final class Errores {
  private final Map<String, String> porCampo = new LinkedHashMap<>();

  public Errores si(boolean falla, String campo, String mensaje) {
    if (falla) porCampo.putIfAbsent(campo, mensaje);
    return this;
  }

  /** Comprueba que haya texto y que quepa en su columna. */
  public Errores texto(String valor, int maximo, String campo, String mensaje) {
    si(valor == null || valor.isBlank(), campo, mensaje);
    return si(valor != null && valor.strip().length() > maximo, campo, "Usa como máximo " + maximo + " caracteres.");
  }

  public boolean tiene(String campo) {
    return porCampo.containsKey(campo);
  }

  public void lanzar() {
    if (!porCampo.isEmpty()) throw ReglaException.campos(porCampo);
  }
}
