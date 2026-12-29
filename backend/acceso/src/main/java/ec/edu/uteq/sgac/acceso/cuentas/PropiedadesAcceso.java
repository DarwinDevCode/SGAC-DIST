package ec.edu.uteq.sgac.acceso.cuentas;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

/**
 * @param dominioCorreo dominio institucional admitido, sin «@» (RF-002)
 * @param vigenciaSesion tiempo máximo desde el ingreso; al cumplirse hay que ingresar otra vez
 * @param intentosMaximos contraseñas erróneas seguidas antes del bloqueo temporal
 * @param administrador primera cuenta, que solo se crea si no existe ningún administrador
 */
@ConfigurationProperties("sgac.acceso")
public record PropiedadesAcceso(
    Resource clavePrivada,
    String dominioCorreo,
    int longitudMinimaClave,
    Duration vigenciaToken,
    Duration vigenciaSesion,
    int intentosMaximos,
    Duration bloqueo,
    Administrador administrador) {

  public record Administrador(String correo, String cedula, String clave) {}
}
