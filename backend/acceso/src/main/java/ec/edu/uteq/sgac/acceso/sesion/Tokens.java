package ec.edu.uteq.sgac.acceso.sesion;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import ec.edu.uteq.sgac.acceso.cuentas.PropiedadesAcceso;
import ec.edu.uteq.sgac.acceso.cuentas.RolAsignado;
import ec.edu.uteq.sgac.comun.seguridad.PropiedadesSeguridad;
import ec.edu.uteq.sgac.comun.seguridad.SeguridadAutoConfig;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual.Claims;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.interfaces.RSAPrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

/**
 * Emite los dos tokens de una sesión, firmados con RS256 (ADR-004):
 * el de acceso, de pocos minutos, que valida cada servicio; y el de renovación, que solo lee Acceso y viaja en una cookie.
 */
@Component
class Tokens {
  private static final String AUDIENCIA_RENOVACION = "sgac-renovacion";
  private static final String HUELLA = "huella";

  /** @param vence momento en que hay que ingresar otra vez; renovar no lo prolonga */
  record Renovacion(int idUsuario, Integer idAsignacion, String huella, Instant vence) {}

  private final JwtEncoder emisor;
  private final JwtDecoder lector;
  private final PropiedadesSeguridad seguridad;
  private final Duration vigencia;

  Tokens(PropiedadesAcceso acceso, PropiedadesSeguridad seguridad) throws IOException {
    RSAPrivateKey privada;
    try (var entrada = acceso.clavePrivada().getInputStream()) {
      privada = RsaKeyConverters.pkcs8().convert(entrada);
    }
    var llave = new RSAKey.Builder(seguridad.llave()).privateKey(privada).build();
    this.emisor = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(llave)));
    this.lector = SeguridadAutoConfig.decodificador(seguridad, AUDIENCIA_RENOVACION);
    this.seguridad = seguridad;
    this.vigencia = acceso.vigenciaToken();
  }

  /** @param rol nulo si la cuenta no tiene roles o debe cambiar su contraseña: con ese token no se accede a ningún módulo */
  String acceso(int idUsuario, RolAsignado rol) {
    var datos = datos(idUsuario, seguridad.audiencia(), Instant.now().plus(vigencia));
    if (rol != null) {
      datos.claim(Claims.ROL, rol.rol()).claim(Claims.ASIGNACION, rol.idAsignacion());
      if (rol.idUnidad() != null) datos.claim(Claims.UNIDAD, rol.idUnidad());
      if (rol.idCarrera() != null) datos.claim(Claims.CARRERA, rol.idCarrera());
    }
    return firmar(datos);
  }

  String renovacion(Renovacion r) {
    var datos = datos(r.idUsuario(), AUDIENCIA_RENOVACION, r.vence()).claim(HUELLA, r.huella());
    if (r.idAsignacion() != null) datos.claim(Claims.ASIGNACION, r.idAsignacion());
    return firmar(datos);
  }

  Optional<Renovacion> leerRenovacion(String token) {
    try {
      Jwt t = lector.decode(token);
      Number asignacion = t.getClaim(Claims.ASIGNACION);
      return Optional.of(new Renovacion(Integer.parseInt(t.getSubject()), asignacion == null ? null : asignacion.intValue(), t.getClaimAsString(HUELLA), t.getExpiresAt()));
    } catch (JwtException e) {
      return Optional.empty();
    }
  }

  long segundosDeVigencia() {
    return vigencia.toSeconds();
  }

  /** Cambia cuando cambia la contraseña, así que las sesiones abiertas con la anterior dejan de renovarse. */
  static String huella(String claveDerivada) {
    try {
      byte[] h = MessageDigest.getInstance("SHA-256").digest(claveDerivada.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(h, 0, 16);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private JwtClaimsSet.Builder datos(int idUsuario, String audiencia, Instant vence) {
    return JwtClaimsSet.builder().issuer(seguridad.emisor()).audience(List.of(audiencia)).subject(String.valueOf(idUsuario))
        .issuedAt(Instant.now()).expiresAt(vence);
  }

  private String firmar(JwtClaimsSet.Builder datos) {
    return emisor.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), datos.build())).getTokenValue();
  }
}
