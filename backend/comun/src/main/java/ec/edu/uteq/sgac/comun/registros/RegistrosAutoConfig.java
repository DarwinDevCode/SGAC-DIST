package ec.edu.uteq.sgac.comun.registros;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
public class RegistrosAutoConfig {

  @Bean
  RegistroDeSolicitudes registroDeSolicitudes() {
    return new RegistroDeSolicitudes();
  }
}
