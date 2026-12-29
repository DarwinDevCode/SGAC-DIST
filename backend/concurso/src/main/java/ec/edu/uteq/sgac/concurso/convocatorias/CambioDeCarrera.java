package ec.edu.uteq.sgac.concurso.convocatorias;

import ec.edu.uteq.sgac.comun.copias.CambioDeAsignatura;
import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.concurso.cuentas.Administradores;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Acceso impide cambiar de carrera una asignatura con ofertas, pero una oferta puede registrarse después de esa comprobación y
 * antes de que el cambio llegue aquí. En ese caso no se deshace nada: se avisa a los administradores para que lo revisen.
 */
@Component
public class CambioDeCarrera implements CambioDeAsignatura {

  /** @param carrera la de la convocatoria, que es la que tenía la asignatura al ofertarla */
  private record Oferta(int idOferta, int idAsignatura, String asignatura, int idConvocatoria, String convocatoria, String carrera) {}

  private record DatosEvento(int idOferta, int idAsignatura, String asignatura, int idConvocatoria, String convocatoria, String carreraAnterior,
      List<Integer> destinatarios) {}

  private final JdbcClient jdbc;
  private final BandejaSalida bandeja;
  private final Administradores administradores;

  CambioDeCarrera(JdbcClient jdbc, BandejaSalida bandeja, Administradores administradores) {
    this.jdbc = jdbc;
    this.bandeja = bandeja;
    this.administradores = administradores;
  }

  /** Cuentan todas las ofertas: también las de un borrador y las retiradas. */
  @Transactional(readOnly = true)
  public boolean tieneOfertas(int idAsignatura) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM seleccion.oferta WHERE id_asignatura = :id)").param("id", idAsignatura).query(Boolean.class).single();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void informar(int idAsignatura, int idCarreraNueva) {
    List<Oferta> ofertas = jdbc.sql("""
        SELECT o.id_oferta, o.id_asignatura, a.nombre AS asignatura, c.id_convocatoria, c.nombre AS convocatoria, k.nombre AS carrera
          FROM seleccion.oferta o JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN academico.asignatura a USING (id_asignatura)
          JOIN academico.carrera k ON k.id_carrera = c.id_carrera
         WHERE o.id_asignatura = :asignatura AND c.id_carrera <> :nueva ORDER BY o.id_oferta""")
        .param("asignatura", idAsignatura).param("nueva", idCarreraNueva).query(Oferta.class).list();
    if (ofertas.isEmpty()) return;
    List<Integer> destinatarios = administradores.activos();
    for (Oferta o : ofertas) {
      bandeja.registrar(Topologia.OFERTA_CARRERA_ANTERIOR, "seleccion.oferta", o.idOferta(),
          new DatosEvento(o.idOferta(), o.idAsignatura(), o.asignatura(), o.idConvocatoria(), o.convocatoria(), o.carrera(), destinatarios));
    }
  }
}
