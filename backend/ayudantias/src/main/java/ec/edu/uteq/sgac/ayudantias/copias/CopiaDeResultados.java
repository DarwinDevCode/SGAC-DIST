package ec.edu.uteq.sgac.ayudantias.copias;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Copia de los resultados publicados y de las condiciones con que se designa. El dueño es Concurso. */
@Repository
class CopiaDeResultados {

  record Resultados(int idConvocatoria, String convocatoria, int idCarrera, int idPeriodo, Version version, List<Oferta> ofertas) {}

  record Version(int id, String nombre, BigDecimal puntajeMinimo, int maxAyudantias, String periodicidadInforme, int umbralIncumplimientos, List<Modalidad> modalidades, List<Causal> causales) {}

  record Modalidad(int id, String nombre, BigDecimal horasMin, BigDecimal horasMax, boolean practicaLaboral) {}

  record Causal(int id, String tipo, String descripcion) {}

  record Oferta(int id, int idAsignatura, int idModalidad, BigDecimal horasSemanales, int cupos, String estado, List<Puesto> postulaciones) {}

  record Puesto(int id, int idEstudiante, boolean practicaLaboral, String estado, BigDecimal puntajeTotal, int posicion) {}

  private final JdbcClient jdbc;

  CopiaDeResultados(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** La convocatoria viaja completa: si ya se aplicó un cambio más reciente, este no hace nada. */
  @Transactional(propagation = Propagation.MANDATORY)
  void aplicar(Resultados d, long secuencia) {
    version(d.version(), secuencia);
    int aplicada = jdbc.sql("""
        INSERT INTO seleccion.convocatoria AS t (id_convocatoria, id_periodo, id_carrera, id_version, nombre, estado, secuencia_origen)
        VALUES (:id, :periodo, :carrera, :version, :nombre, 'RESULTADOS_PUBLICADOS', :secuencia)
        ON CONFLICT (id_convocatoria) DO UPDATE SET nombre = excluded.nombre, estado = excluded.estado, secuencia_origen = excluded.secuencia_origen
         WHERE t.secuencia_origen < excluded.secuencia_origen""")
        .param("id", d.idConvocatoria()).param("periodo", d.idPeriodo()).param("carrera", d.idCarrera()).param("version", d.version().id())
        .param("nombre", d.convocatoria()).param("secuencia", secuencia).update();
    if (aplicada == 0) return;
    for (Oferta o : d.ofertas()) {
      jdbc.sql("""
          INSERT INTO seleccion.oferta (id_oferta, id_convocatoria, id_asignatura, id_modalidad, horas_semanales, cupos, estado, secuencia_origen)
          VALUES (:id, :convocatoria, :asignatura, :modalidad, :horas, :cupos, :estado, :secuencia)
          ON CONFLICT (id_oferta) DO UPDATE SET cupos = excluded.cupos, estado = excluded.estado, secuencia_origen = excluded.secuencia_origen""")
          .param("id", o.id()).param("convocatoria", d.idConvocatoria()).param("asignatura", o.idAsignatura()).param("modalidad", o.idModalidad())
          .param("horas", o.horasSemanales()).param("cupos", o.cupos()).param("estado", o.estado()).param("secuencia", secuencia).update();
      o.postulaciones().forEach(p -> puesto(o.id(), p, secuencia));
    }
    excluir(d.idConvocatoria(), secuencia);
  }

  /** Una corrección puede sacar a alguien del concurso: ya no viene en el evento y deja de tener un puesto (RF-061). */
  private void excluir(int idConvocatoria, long secuencia) {
    String ausentes = "SELECT id_postulacion FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta) WHERE o.id_convocatoria = :convocatoria AND p.secuencia_origen < :secuencia";
    jdbc.sql("DELETE FROM seleccion.resultado WHERE id_postulacion IN (" + ausentes + ")").param("convocatoria", idConvocatoria).param("secuencia", secuencia).update();
    jdbc.sql("UPDATE seleccion.postulacion SET estado = 'NO_ADMITIDA', secuencia_origen = :secuencia WHERE id_postulacion IN (" + ausentes + ")").param("convocatoria", idConvocatoria).param("secuencia", secuencia).update();
  }

  private void puesto(int idOferta, Puesto p, long secuencia) {
    jdbc.sql("""
        INSERT INTO seleccion.postulacion (id_postulacion, id_oferta, id_estudiante, practica_laboral, estado, secuencia_origen)
        VALUES (:id, :oferta, :estudiante, :practica, :estado, :secuencia)
        ON CONFLICT (id_postulacion) DO UPDATE SET estado = excluded.estado, secuencia_origen = excluded.secuencia_origen""")
        .param("id", p.id()).param("oferta", idOferta).param("estudiante", p.idEstudiante()).param("practica", p.practicaLaboral())
        .param("estado", p.estado()).param("secuencia", secuencia).update();
    jdbc.sql("""
        INSERT INTO seleccion.resultado (id_postulacion, puntaje_total, posicion, secuencia_origen) VALUES (:id, :puntaje, :posicion, :secuencia)
        ON CONFLICT (id_postulacion) DO UPDATE SET puntaje_total = excluded.puntaje_total, posicion = excluded.posicion, secuencia_origen = excluded.secuencia_origen""")
        .param("id", p.id()).param("puntaje", p.puntajeTotal()).param("posicion", p.posicion()).param("secuencia", secuencia).update();
  }

  /** Una versión con convocatorias ya no cambia (RN-24): basta con guardarla la primera vez. */
  private void version(Version v, long secuencia) {
    int nueva = jdbc.sql("""
        INSERT INTO normativa.version_normativa (id_version, nombre, puntaje_minimo, max_ayudantias, periodicidad_informe, umbral_incumplimientos, secuencia_origen)
        VALUES (:id, :nombre, :minimo, :maximo, :periodicidad, :umbral, :secuencia) ON CONFLICT (id_version) DO NOTHING""")
        .param("id", v.id()).param("nombre", v.nombre()).param("minimo", v.puntajeMinimo()).param("maximo", v.maxAyudantias())
        .param("periodicidad", v.periodicidadInforme()).param("umbral", v.umbralIncumplimientos()).param("secuencia", secuencia).update();
    if (nueva == 0) return;
    for (Modalidad m : v.modalidades()) {
      jdbc.sql("""
          INSERT INTO normativa.modalidad (id_modalidad, id_version, nombre, horas_min, horas_max, practica_laboral, secuencia_origen)
          VALUES (:id, :version, :nombre, :minimo, :maximo, :practica, :secuencia)""")
          .param("id", m.id()).param("version", v.id()).param("nombre", m.nombre()).param("minimo", m.horasMin()).param("maximo", m.horasMax())
          .param("practica", m.practicaLaboral()).param("secuencia", secuencia).update();
    }
    for (Causal c : v.causales()) {
      jdbc.sql("INSERT INTO normativa.causal_terminacion (id_causal, id_version, tipo, descripcion, secuencia_origen) VALUES (:id, :version, :tipo, :descripcion, :secuencia)")
          .param("id", c.id()).param("version", v.id()).param("tipo", c.tipo()).param("descripcion", c.descripcion()).param("secuencia", secuencia).update();
    }
  }
}
