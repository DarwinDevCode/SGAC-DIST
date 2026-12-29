package ec.edu.uteq.sgac.gateway;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param limitePorUsuario solicitudes por minuto de una persona con sesión iniciada
 * @param limitePorDireccion solicitudes por minuto sin sesión desde una dirección
 * @param limiteDeIngresos intentos de ingreso y registros por minuto desde una dirección
 * @param esperaDeArchivos cuánto se espera la respuesta a una carga de archivos
 */
@ConfigurationProperties("sgac.gateway")
record PropiedadesGateway(int limitePorUsuario, int limitePorDireccion, int limiteDeIngresos, Duration esperaDeArchivos, Map<String, Servicio> servicios) {

  /**
   * @param url dirección del servicio; pueden ser varias, o una que resuelva a varias instancias
   * @param rutas primer segmento, después de /api/v1, de lo que atiende el servicio
   */
  record Servicio(List<URI> url, List<String> rutas) {}
}
