package ec.edu.uteq.sgac.gateway;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param limitePorUsuario solicitudes por minuto de una persona con sesión iniciada
 * @param limitePorDireccion solicitudes por minuto sin sesión desde una dirección
 * @param limiteDeIngresos intentos de ingreso y registros por minuto desde una dirección
 */
@ConfigurationProperties("sgac.gateway")
record PropiedadesGateway(int limitePorUsuario, int limitePorDireccion, int limiteDeIngresos, Map<String, Servicio> servicios) {

  /** @param rutas primer segmento, después de /api/v1, de lo que atiende el servicio */
  record Servicio(URI url, List<String> rutas) {}
}
