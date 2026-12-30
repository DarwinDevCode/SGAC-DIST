package ec.edu.uteq.sgac.ayudantias;

import ec.edu.uteq.sgac.comun.archivos.Archivos;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import(Archivos.Configuracion.class)
public class Ayudantias {
  public static void main(String[] args) {
    SpringApplication.run(Ayudantias.class, args);
  }
}
