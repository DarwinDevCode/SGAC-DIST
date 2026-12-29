package ec.edu.uteq.sgac.acceso.cuentas;

import ec.edu.uteq.sgac.comun.errores.Errores;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Contraseñas: solo se guarda su derivación con Argon2 (RNF-002). */
@Component
public class Claves {
  /** Derivar una contraseña enorme consumiría memoria y procesador sin aportar seguridad. */
  private static final int LONGITUD_MAXIMA = 128;
  /** Sin caracteres que se confundan al leer o dictar la contraseña temporal. */
  private static final String ALFABETO = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789";
  private static final int LONGITUD_TEMPORAL = 12;

  /** Cada derivación ocupa 16 MB durante décimas de segundo; más a la vez agotarían la memoria del servicio. */
  private static final int SIMULTANEAS = 4;

  private final Semaphore turnos = new Semaphore(SIMULTANEAS, true);
  private final PasswordEncoder argon2 = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
  private final SecureRandom azar = new SecureRandom();
  private final String senuelo = argon2.encode(temporal());
  private final int longitudMinima;

  Claves(PropiedadesAcceso p) {
    this.longitudMinima = p.longitudMinimaClave();
  }

  public String derivar(String clave) {
    return conTurno(() -> argon2.encode(clave));
  }

  public boolean coincide(String clave, String derivada) {
    return clave.length() <= LONGITUD_MAXIMA && conTurno(() -> argon2.matches(clave, derivada));
  }

  private <T> T conTurno(Supplier<T> calculo) {
    turnos.acquireUninterruptibly();
    try {
      return calculo.get();
    } finally {
      turnos.release();
    }
  }

  /** Gasta el mismo tiempo que una comprobación real, para que la demora no revele si el correo existe. */
  public void simularComprobacion(String clave) {
    coincide(clave, senuelo);
  }

  public String temporal() {
    var s = new StringBuilder(LONGITUD_TEMPORAL);
    for (int i = 0; i < LONGITUD_TEMPORAL; i++) s.append(ALFABETO.charAt(azar.nextInt(ALFABETO.length())));
    return s.toString();
  }

  /** La cédula y el correo son datos que otras personas conocen: una contraseña que los contenga se adivina. */
  public void validar(Errores e, String clave, String confirmacion, String cedula, String correo) {
    boolean vacia = clave == null || clave.isBlank();
    e.si(vacia, "clave", "Escribe una contraseña.");
    if (!vacia) {
      e.si(clave.length() < longitudMinima, "clave", "Usa al menos " + longitudMinima + " caracteres.");
      e.si(clave.length() > LONGITUD_MAXIMA, "clave", "Usa como máximo " + LONGITUD_MAXIMA + " caracteres.");
      e.si(contiene(clave, cedula), "clave", "La contraseña no puede contener tu cédula.");
      e.si(contiene(clave, correo == null ? null : correo.split("@", 2)[0]), "clave", "La contraseña no puede contener tu usuario de correo.");
    }
    e.si(confirmacion == null || confirmacion.isEmpty(), "confirmacion", "Confirma la contraseña.");
    e.si(!vacia && !clave.equals(confirmacion), "confirmacion", "Las contraseñas no coinciden.");
  }

  private static boolean contiene(String clave, String dato) {
    // Un dato de una o dos letras aparecería en casi cualquier contraseña
    return dato != null && dato.strip().length() > 2 && clave.toLowerCase(Locale.ROOT).contains(dato.strip().toLowerCase(Locale.ROOT));
  }
}
