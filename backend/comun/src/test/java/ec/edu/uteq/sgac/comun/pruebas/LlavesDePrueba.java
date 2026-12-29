package ec.edu.uteq.sgac.comun.pruebas;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.function.Consumer;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Par de claves que se genera en cada ejecución de las pruebas; no se guarda ninguna clave en el repositorio. */
public final class LlavesDePrueba {
  private static final KeyPair PAR = generar();
  private static final Path CARPETA = carpeta();

  private LlavesDePrueba() {}

  public static Path publica() {
    return CARPETA.resolve("publica.pem");
  }

  public static Path privada() {
    return CARPETA.resolve("privada.pem");
  }

  /** Token válido de un usuario con un rol, como el que emite Acceso. */
  public static String token(int usuario, String rol) {
    return token(usuario, rol, c -> {});
  }

  public static String token(int usuario, String rol, Consumer<JwtClaimsSet.Builder> cambios) {
    return firmar(PAR, usuario, rol, cambios);
  }

  /** Token bien formado, pero firmado con otra clave. */
  public static String tokenFalsificado(int usuario, String rol) {
    return firmar(generar(), usuario, rol, c -> {});
  }

  private static String firmar(KeyPair par, int usuario, String rol, Consumer<JwtClaimsSet.Builder> cambios) {
    var datos = JwtClaimsSet.builder().issuer("sgac-acceso").audience(List.of("sgac-api")).subject(String.valueOf(usuario))
        .issuedAt(Instant.now()).expiresAt(Instant.now().plus(Duration.ofMinutes(5)));
    if (rol != null) datos.claim("rol", rol);
    cambios.accept(datos);
    var llave = new RSAKey.Builder((RSAPublicKey) par.getPublic()).privateKey((RSAPrivateKey) par.getPrivate()).build();
    return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(llave)))
        .encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), datos.build())).getTokenValue();
  }

  private static KeyPair generar() {
    try {
      var g = KeyPairGenerator.getInstance("RSA");
      g.initialize(2048);
      return g.generateKeyPair();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static Path carpeta() {
    try {
      Path c = Files.createDirectories(Path.of("target", "llaves-de-prueba")).toAbsolutePath();
      Files.writeString(c.resolve("publica.pem"), pem("PUBLIC KEY", PAR.getPublic().getEncoded()));
      Files.writeString(c.resolve("privada.pem"), pem("PRIVATE KEY", PAR.getPrivate().getEncoded()));
      return c;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String pem(String tipo, byte[] contenido) {
    return "-----BEGIN " + tipo + "-----\n" + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(contenido) + "\n-----END " + tipo + "-----\n";
  }
}
