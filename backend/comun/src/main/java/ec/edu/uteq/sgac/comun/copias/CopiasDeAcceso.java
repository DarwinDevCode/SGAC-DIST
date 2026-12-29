package ec.edu.uteq.sgac.comun.copias;

import ec.edu.uteq.sgac.comun.eventos.SobreEvento;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** Copias de cuentas y catálogos (ADR-005). Las usan los servicios que las necesitan completas: Concurso y Ayudantías. */
public class CopiasDeAcceso {
  private final CopiaDeCuentas cuentas;
  private final CopiaDeCatalogos catalogos;
  private final JsonMapper json;

  CopiasDeAcceso(CopiaDeCuentas cuentas, CopiaDeCatalogos catalogos, JsonMapper json) {
    this.cuentas = cuentas;
    this.catalogos = catalogos;
    this.json = json;
  }

  /** Devuelve falso si el evento no es de Acceso. */
  public boolean aplicar(SobreEvento e) {
    switch (e.tipo()) {
      case Topologia.CUENTA_ACTUALIZADA -> cuentas.aplicar(json.treeToValue(e.datos(), CopiaDeCuentas.Cuenta.class), e.secuencia());
      case Topologia.CATALOGO_ACTUALIZADO -> catalogos.aplicar(json.treeToValue(e.datos(), CopiaDeCatalogos.Cambio.class), e.secuencia());
      default -> {
        return false;
      }
    }
    return true;
  }

  /** Cada servicio que tenga las copias la importa. */
  @Configuration
  public static class Configuracion {
    @Bean
    CopiaDeCuentas copiaDeCuentas(JdbcClient jdbc) {
      return new CopiaDeCuentas(jdbc);
    }

    @Bean
    CopiaDeCatalogos copiaDeCatalogos(JdbcClient jdbc, JsonMapper json, ObjectProvider<CambioDeAsignatura> alCambiar) {
      return new CopiaDeCatalogos(jdbc, json, alCambiar.getIfAvailable(() -> (asignatura, carrera) -> { }));
    }

    @Bean
    CopiasDeAcceso copiasDeAcceso(CopiaDeCuentas cuentas, CopiaDeCatalogos catalogos, JsonMapper json) {
      return new CopiasDeAcceso(cuentas, catalogos, json);
    }

    @Bean
    CuentaAlDia cuentaAlDia(CopiaDeCuentas cuentas, RestClient.Builder constructor, PlatformTransactionManager t, @Value("${sgac.acceso.url}") String url, @Value("${sgac.acceso.espera}") Duration espera) {
      return new CuentaAlDia(cuentas, constructor, t, url, espera);
    }
  }
}
