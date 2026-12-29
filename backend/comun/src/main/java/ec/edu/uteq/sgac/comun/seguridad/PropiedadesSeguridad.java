package ec.edu.uteq.sgac.comun.seguridad;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.interfaces.RSAPublicKey;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;

/**
 * @param clavePublica clave con la que se comprueba la firma de los tokens; el servicio no arranca sin ella
 * @param emisor valor esperado de «iss»
 * @param audiencia valor esperado de «aud»; distingue el token de acceso del de renovación
 * @param publicas rutas que no exigen token, con el formato «MÉTODO /ruta»
 * @param sinRol rutas que admiten un token sin rol; las demás exigen uno
 */
@ConfigurationProperties("sgac.seguridad")
public record PropiedadesSeguridad(
    Resource clavePublica,
    @DefaultValue("sgac-acceso") String emisor,
    @DefaultValue("sgac-api") String audiencia,
    @DefaultValue List<String> publicas,
    @DefaultValue List<String> sinRol) {

  public RSAPublicKey llave() {
    if (clavePublica == null) throw new IllegalStateException("Falta sgac.seguridad.clave-publica");
    try (var entrada = clavePublica.getInputStream()) {
      return RsaKeyConverters.x509().convert(entrada);
    } catch (IOException e) {
      throw new UncheckedIOException("No se pudo leer la clave pública de los tokens", e);
    }
  }
}
