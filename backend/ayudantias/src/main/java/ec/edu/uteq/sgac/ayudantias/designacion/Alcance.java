package ec.edu.uteq.sgac.ayudantias.designacion;

import ec.edu.uteq.sgac.comun.seguridad.Roles;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ayudantías que ve cada rol (RNF-019): el coordinador, las de su carrera; el Decano, las de su facultad; el docente, las que tiene a su cargo; el estudiante, las suyas.
 * Las consultas nombran «a» a la ayudantía, «p» a la postulación y «c» a la convocatoria.
 */
public final class Alcance {
  /** El primero que no ha terminado: así también sirve para una ayudantía que empieza después o para un cambio programado. */
  static final String DOCENTE_ACTUAL = """
      \sFROM ayudantia.asignacion_docente x JOIN seguridad.usuario d ON d.id_usuario = x.id_docente
        WHERE x.id_ayudantia = a.id_ayudantia AND (x.hasta IS NULL OR x.hasta > soporte.fn_fecha_local()) ORDER BY x.desde LIMIT 1)""";

  private Alcance() {}

  public static String condicion() {
    return switch (rol()) {
      case Roles.COORDINADOR -> "c.id_carrera = :ambito";
      case Roles.DECANO -> ":ambito = (SELECT id_unidad FROM academico.carrera WHERE id_carrera = c.id_carrera)";
      case Roles.DOCENTE -> ":ambito = (SELECT x.id_docente" + DOCENTE_ACTUAL;
      default -> "p.id_estudiante = :ambito";
    };
  }

  /** Valores con los que se completa la condición. Admite otros. */
  public static Map<String, Object> valores() {
    UsuarioActual u = UsuarioActual.obligatorio();
    Integer ambito = switch (u.rol()) {
      case Roles.COORDINADOR -> u.idCarrera();
      case Roles.DECANO -> u.idUnidad();
      default -> Integer.valueOf(u.id());
    };
    // Sin carrera o facultad asignada no ve ninguna
    return new LinkedHashMap<>(Map.of("ambito", ambito == null ? -1 : ambito));
  }

  static boolean coordina() {
    return rol().equals(Roles.COORDINADOR);
  }

  /** El coordinador y el Decano ven además lo que se decidió sobre la ayudantía. */
  static boolean supervisa() {
    return coordina() || rol().equals(Roles.DECANO);
  }

  private static String rol() {
    return UsuarioActual.obligatorio().rol();
  }
}
