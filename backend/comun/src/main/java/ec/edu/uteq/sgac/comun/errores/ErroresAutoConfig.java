package ec.edu.uteq.sgac.comun.errores;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(name = {"org.springframework.dao.DataAccessException", "org.postgresql.util.PSQLException"})
public class ErroresAutoConfig {

  @Bean
  ManejadorErrores manejadorErrores() {
    return new ManejadorErrores();
  }
}
