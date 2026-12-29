package ec.edu.uteq.sgac.acceso;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class Acceso {
  public static void main(String[] args) {
    SpringApplication.run(Acceso.class, args);
  }
}
