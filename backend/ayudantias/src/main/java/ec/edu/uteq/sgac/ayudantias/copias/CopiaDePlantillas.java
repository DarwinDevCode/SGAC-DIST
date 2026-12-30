package ec.edu.uteq.sgac.ayudantias.copias;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Plantillas de los documentos. Concurso las administra; aquí se usa la del certificado (RNF-027). */
@Repository
class CopiaDePlantillas {
  record Actualizada(int idPlantilla, String tipo, int numeroVersion, String contenido, boolean vigente) {}

  private final JdbcClient jdbc;

  CopiaDePlantillas(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  void aplicar(Actualizada p, long secuencia) {
    jdbc.sql("""
        INSERT INTO normativa.plantilla_documento AS d (id_plantilla, tipo, numero_version, contenido, vigente, secuencia_origen) VALUES (:id, :tipo, :numero, :contenido, :vigente, :secuencia)
        ON CONFLICT (id_plantilla) DO UPDATE SET contenido = excluded.contenido, vigente = excluded.vigente, secuencia_origen = excluded.secuencia_origen
         WHERE d.secuencia_origen < excluded.secuencia_origen""")
        .param("id", p.idPlantilla()).param("tipo", p.tipo()).param("numero", p.numeroVersion()).param("contenido", p.contenido()).param("vigente", p.vigente()).param("secuencia", secuencia).update();
  }
}
