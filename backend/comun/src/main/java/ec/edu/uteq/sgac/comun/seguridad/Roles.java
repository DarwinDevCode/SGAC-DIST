package ec.edu.uteq.sgac.comun.seguridad;

/** Roles que se asignan a una cuenta (RF-004). Los contextuales, comisión y ayudante, no viajan en el token. */
public final class Roles {
  public static final String ADMINISTRADOR = "ADMINISTRADOR";
  public static final String GESTOR_NORMATIVO = "GESTOR_NORMATIVO";
  public static final String COORDINADOR = "COORDINADOR";
  public static final String DECANO = "DECANO";
  public static final String DOCENTE = "DOCENTE";
  public static final String ESTUDIANTE = "ESTUDIANTE";

  static final String[] TODOS = {ADMINISTRADOR, GESTOR_NORMATIVO, COORDINADOR, DECANO, DOCENTE, ESTUDIANTE};

  private Roles() {}
}
