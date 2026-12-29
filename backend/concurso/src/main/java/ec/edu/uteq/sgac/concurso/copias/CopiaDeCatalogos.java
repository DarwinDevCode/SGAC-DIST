package ec.edu.uteq.sgac.concurso.copias;

import ec.edu.uteq.sgac.concurso.convocatorias.CambioDeCarrera;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.SimplePropertySqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Copia de los catálogos académicos. El dueño es Acceso. */
@Repository
class CopiaDeCatalogos {
  private static final String SECUENCIA = "secuencia";

  record Cambio(String catalogo, JsonNode registro) {}

  record Unidad(int idUnidad, String nombre, boolean activo) {}

  record Carrera(int idCarrera, int idUnidad, String codigo, String nombre, boolean activo) {}

  record Periodo(int idPeriodo, String nombre, LocalDate fechaInicio, LocalDate fechaFin, boolean vigente) {}

  record Asignatura(int idAsignatura, int idCarrera, String codigo, String nombre, int nivel, boolean activo) {}

  record Responsable(int idResponsable, int idAsignatura, int idPeriodo, int idDocente) {}

  private final JdbcClient jdbc;
  private final JsonMapper json;
  private final CambioDeCarrera cambioDeCarrera;

  CopiaDeCatalogos(JdbcClient jdbc, JsonMapper json, CambioDeCarrera cambioDeCarrera) {
    this.jdbc = jdbc;
    this.json = json;
    this.cambioDeCarrera = cambioDeCarrera;
  }

  /** La condición final de cada consulta descarta un cambio más antiguo que el que ya se aplicó. */
  @Transactional(propagation = Propagation.MANDATORY)
  void aplicar(Cambio c, long secuencia) {
    switch (c.catalogo()) {
      case "UNIDAD" -> guardar(json.treeToValue(c.registro(), Unidad.class), secuencia, """
          INSERT INTO academico.unidad_academica AS t (id_unidad, nombre, activo, secuencia_origen) VALUES (:idUnidad, :nombre, :activo, :secuencia)
          ON CONFLICT (id_unidad) DO UPDATE SET nombre = excluded.nombre, activo = excluded.activo, secuencia_origen = excluded.secuencia_origen
           WHERE t.secuencia_origen < excluded.secuencia_origen""");
      case "CARRERA" -> guardar(json.treeToValue(c.registro(), Carrera.class), secuencia, """
          INSERT INTO academico.carrera AS t (id_carrera, id_unidad, codigo, nombre, activo, secuencia_origen)
          VALUES (:idCarrera, :idUnidad, :codigo, :nombre, :activo, :secuencia)
          ON CONFLICT (id_carrera) DO UPDATE SET id_unidad = excluded.id_unidad, codigo = excluded.codigo, nombre = excluded.nombre,
                 activo = excluded.activo, secuencia_origen = excluded.secuencia_origen
           WHERE t.secuencia_origen < excluded.secuencia_origen""");
      case "PERIODO" -> guardar(json.treeToValue(c.registro(), Periodo.class), secuencia, """
          INSERT INTO academico.periodo_academico AS t (id_periodo, nombre, fecha_inicio, fecha_fin, vigente, secuencia_origen)
          VALUES (:idPeriodo, :nombre, :fechaInicio, :fechaFin, :vigente, :secuencia)
          ON CONFLICT (id_periodo) DO UPDATE SET nombre = excluded.nombre, fecha_inicio = excluded.fecha_inicio, fecha_fin = excluded.fecha_fin,
                 vigente = excluded.vigente, secuencia_origen = excluded.secuencia_origen
           WHERE t.secuencia_origen < excluded.secuencia_origen""");
      case "RESPONSABLE" -> guardar(json.treeToValue(c.registro(), Responsable.class), secuencia, """
          INSERT INTO academico.responsable_asignatura AS t (id_responsable, id_asignatura, id_periodo, id_docente, secuencia_origen)
          VALUES (:idResponsable, :idAsignatura, :idPeriodo, :idDocente, :secuencia)
          ON CONFLICT (id_responsable) DO UPDATE SET id_asignatura = excluded.id_asignatura, id_periodo = excluded.id_periodo,
                 id_docente = excluded.id_docente, secuencia_origen = excluded.secuencia_origen
           WHERE t.secuencia_origen < excluded.secuencia_origen""");
      case "ASIGNATURA" -> asignatura(json.treeToValue(c.registro(), Asignatura.class), secuencia);
      default -> throw new IllegalArgumentException("Catálogo no esperado: " + c.catalogo());
    }
  }

  /**
   * Bloquea la asignatura antes de cambiarla. Quien registra una oferta bloquea la misma fila, así que la oferta ya ve la
   * carrera nueva o este método ya ve la oferta.
   */
  private void asignatura(Asignatura a, long secuencia) {
    Optional<Integer> anterior = jdbc.sql("SELECT id_carrera FROM academico.asignatura WHERE id_asignatura = :id FOR UPDATE")
        .param("id", a.idAsignatura()).query(Integer.class).optional();
    boolean aplicada = guardar(a, secuencia, """
        INSERT INTO academico.asignatura AS t (id_asignatura, id_carrera, codigo, nombre, nivel, activo, secuencia_origen)
        VALUES (:idAsignatura, :idCarrera, :codigo, :nombre, :nivel, :activo, :secuencia)
        ON CONFLICT (id_asignatura) DO UPDATE SET id_carrera = excluded.id_carrera, codigo = excluded.codigo, nombre = excluded.nombre,
               nivel = excluded.nivel, activo = excluded.activo, secuencia_origen = excluded.secuencia_origen
         WHERE t.secuencia_origen < excluded.secuencia_origen""");
    if (aplicada && anterior.isPresent() && anterior.get() != a.idCarrera()) cambioDeCarrera.informar(a.idAsignatura(), a.idCarrera());
  }

  private boolean guardar(Object registro, long secuencia, String consulta) {
    var datos = new SimplePropertySqlParameterSource(registro) {
      @Override
      public boolean hasValue(String nombre) {
        return nombre.equals(SECUENCIA) || super.hasValue(nombre);
      }

      @Override
      public Object getValue(String nombre) {
        return nombre.equals(SECUENCIA) ? secuencia : super.getValue(nombre);
      }
    };
    return jdbc.sql(consulta).paramSource(datos).update() == 1;
  }
}
