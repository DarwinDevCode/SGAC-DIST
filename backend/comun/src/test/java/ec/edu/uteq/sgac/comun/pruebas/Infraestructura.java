package ec.edu.uteq.sgac.comun.pruebas;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/**
 * PostgreSQL y RabbitMQ reales para las pruebas. El servicio trabaja con una cuenta limitada, igual que en el despliegue,
 * para que una falta de permisos se detecte aquí y no al instalar.
 */
@TestConfiguration(proxyBeanMethods = false)
public class Infraestructura {
  private static final String CLAVE = "solo-para-pruebas";

  /** Se comparten entre todas las pruebas de un módulo; Testcontainers los elimina al terminar. */
  private static final PostgreSQLContainer BD = new PostgreSQLContainer("postgres:18.7-alpine").withDatabaseName("sgac")
      .withUsername("propietario").withPassword(CLAVE).withInitScript("crear-usuario-de-prueba.sql");
  private static final RabbitMQContainer MQ = new RabbitMQContainer("rabbitmq:4.4.2-management-alpine");

  static {
    Startables.deepStart(BD, MQ).join();
  }

  /** Conexión con la cuenta dueña de las tablas, para preparar o revisar datos que el servicio no puede tocar. */
  public static JdbcClient propietario() {
    return JdbcClient.create(new DriverManagerDataSource(BD.getJdbcUrl(), BD.getUsername(), BD.getPassword()));
  }

  @Bean
  DynamicPropertyRegistrar propiedades() {
    var bd = BD;
    var mq = MQ;
    return r -> {
      r.add("spring.datasource.url", bd::getJdbcUrl);
      r.add("spring.datasource.username", () -> "servicio");
      r.add("spring.datasource.password", () -> CLAVE);
      r.add("spring.flyway.url", bd::getJdbcUrl);
      r.add("spring.flyway.user", bd::getUsername);
      r.add("spring.flyway.password", bd::getPassword);
      r.add("spring.rabbitmq.host", mq::getHost);
      r.add("spring.rabbitmq.port", mq::getAmqpPort);
      r.add("spring.rabbitmq.username", mq::getAdminUsername);
      r.add("spring.rabbitmq.password", mq::getAdminPassword);
      r.add("sgac.seguridad.clave-publica", () -> LlavesDePrueba.publica().toUri().toString());
      r.add("sgac.acceso.clave-privada", () -> LlavesDePrueba.privada().toUri().toString());
    };
  }
}
