package ec.edu.uteq.sgac.comun.datos;

import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

@AutoConfiguration(
    afterName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
    beforeName = "org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration")
@ConditionalOnClass({JdbcTransactionManager.class, DataSource.class})
@ConditionalOnBean(DataSource.class)
public class DatosAutoConfig {

  @Bean
  PlatformTransactionManager transactionManager(DataSource origen) {
    return new TransaccionesAuditadas(origen);
  }
}
