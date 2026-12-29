package ec.edu.uteq.sgac.concurso.inicio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Activa el reglamento con una resolución ficticia, solo con el perfil «demo» y en una base sin resoluciones. En un sistema real
 * lo activa el gestor normativo con la resolución de la Facultad.
 */
@Component
@Profile("demo")
class DatosDeDemostracion implements ApplicationRunner {
  private static final Logger REGISTRO = LoggerFactory.getLogger(DatosDeDemostracion.class);

  private final JdbcClient jdbc;

  DatosDeDemostracion(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    // Las dos instancias pueden arrancar a la vez: solo una los crea
    jdbc.sql("SELECT pg_advisory_xact_lock(hashtext('datos-de-demostracion'))").query((f, i) -> 0).list();
    if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM soporte.resolucion)").query(Boolean.class).single()) return;
    int resolucion = jdbc.sql("INSERT INTO soporte.resolucion (organo, numero, fecha) VALUES ('Consejo Directivo (ficticio)', 'DEMO-001', '2026-10-01') RETURNING id_resolucion")
        .query(Integer.class).single();
    jdbc.sql("UPDATE normativa.version_normativa SET estado = 'VIGENTE', vigente_desde = '2026-10-01', id_resolucion = :id WHERE estado = 'BORRADOR'")
        .param("id", resolucion).update();
    jdbc.sql("""
        INSERT INTO normativa.dia_no_laborable (fecha_inicio, fecha_fin, tipo, descripcion) VALUES
          ('2027-01-01', '2027-01-01', 'FERIADO', 'Año Nuevo'), ('2027-02-08', '2027-02-09', 'FERIADO', 'Carnaval')""").update();
    REGISTRO.info("Se activó el reglamento con una resolución ficticia de demostración");
  }
}
