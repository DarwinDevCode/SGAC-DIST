package ec.edu.uteq.sgac.acceso.catalogos;

import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Avisa a los demás servicios del estado completo de un registro de los catálogos. */
@Component
public class EventosCatalogo {

  /** Están en el orden en que se necesitan: cada catálogo se refiere solo a los anteriores. */
  public enum Catalogo {
    UNIDAD("academico.unidad_academica", "id_unidad"),
    CARRERA("academico.carrera", "id_carrera"),
    PERIODO("academico.periodo_academico", "id_periodo"),
    ASIGNATURA("academico.asignatura", "id_asignatura"),
    RESPONSABLE("academico.responsable_asignatura", "id_responsable");

    final String tabla;
    final String clave;

    Catalogo(String tabla, String clave) {
      this.tabla = tabla;
      this.clave = clave;
    }
  }

  record DatosEvento(Catalogo catalogo, Object registro) {}

  record Unidad(int idUnidad, String nombre, boolean activo) {}

  record Carrera(int idCarrera, int idUnidad, String codigo, String nombre, boolean activo) {}

  record Periodo(int idPeriodo, String nombre, java.time.LocalDate fechaInicio, java.time.LocalDate fechaFin, boolean vigente) {}

  record Asignatura(int idAsignatura, int idCarrera, String codigo, String nombre, int nivel, boolean activo) {}

  record Responsable(int idResponsable, int idAsignatura, int idPeriodo, int idDocente) {}

  private final JdbcClient jdbc;
  private final BandejaSalida bandeja;

  EventosCatalogo(JdbcClient jdbc, BandejaSalida bandeja) {
    this.jdbc = jdbc;
    this.bandeja = bandeja;
  }

  /** Bloquea el registro al leerlo, para que la secuencia mayor lleve siempre el estado más reciente. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void publicar(Catalogo c, int id) {
    Class<?> tipo = switch (c) {
      case UNIDAD -> Unidad.class;
      case CARRERA -> Carrera.class;
      case PERIODO -> Periodo.class;
      case ASIGNATURA -> Asignatura.class;
      case RESPONSABLE -> Responsable.class;
    };
    Object registro = jdbc.sql("SELECT * FROM " + c.tabla + " WHERE " + c.clave + " = :id FOR UPDATE").param("id", id).query(tipo).single();
    bandeja.registrar(Topologia.CATALOGO_ACTUALIZADO, c.tabla, id, new DatosEvento(c, registro));
  }

  @Transactional(readOnly = true)
  public List<Integer> todos(Catalogo c) {
    return jdbc.sql("SELECT " + c.clave + " FROM " + c.tabla + " ORDER BY 1").query(Integer.class).list();
  }
}
