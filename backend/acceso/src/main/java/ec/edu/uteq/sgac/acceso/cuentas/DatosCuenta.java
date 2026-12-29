package ec.edu.uteq.sgac.acceso.cuentas;

import java.util.Locale;

/** Datos personales de una cuenta, con el mismo formato con que se guardan. */
public record DatosCuenta(String cedula, String nombres, String apellidos, String correo) {

  public DatosCuenta {
    cedula = limpio(cedula).toUpperCase(Locale.ROOT);
    nombres = limpio(nombres);
    apellidos = limpio(apellidos);
    correo = limpio(correo).toLowerCase(Locale.ROOT);
  }

  private static String limpio(String s) {
    return s == null ? "" : s.strip().replaceAll("\\s+", " ");
  }
}
