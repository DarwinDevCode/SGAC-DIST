package ec.edu.uteq.sgac.comun.copias;

/** Lo implementa el servicio que debe saber si una asignatura cambia de carrera. */
@FunctionalInterface
public interface CambioDeAsignatura {
  void informar(int idAsignatura, int idCarreraNueva);
}
