package ec.edu.uteq.sgac.comun.seguridad;

import ec.edu.uteq.sgac.comun.errores.RespuestaProblema;
import ec.edu.uteq.sgac.comun.registros.RegistroDeSolicitudes;
import jakarta.servlet.DispatcherType;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

/** Cada servicio valida el token por su cuenta con la clave pública. No hay sesiones en el servidor. */
@AutoConfiguration(beforeName = {
    "org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration",
    "org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration",
    "org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration"})
@EnableConfigurationProperties(PropiedadesSeguridad.class)
@EnableMethodSecurity
public class SeguridadAutoConfig {

  @Bean
  JwtDecoder decodificadorDeAcceso(PropiedadesSeguridad p) {
    return decodificador(p, p.audiencia());
  }

  /** Comprueba firma RS256, vigencia, emisor y audiencia. */
  public static NimbusJwtDecoder decodificador(PropiedadesSeguridad p, String audiencia) {
    NimbusJwtDecoder d = NimbusJwtDecoder.withPublicKey(p.llave()).signatureAlgorithm(SignatureAlgorithm.RS256).build();
    OAuth2TokenValidator<Jwt> destino = new JwtClaimValidator<List<String>>("aud", a -> a != null && a.contains(audiencia));
    d.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(p.emisor()), destino));
    return d;
  }

  @Bean
  SecurityFilterChain cadenaDeSeguridad(HttpSecurity http, PropiedadesSeguridad p, JsonMapper json) throws Exception {
    return http
        // El token viaja en una cabecera, no en una cookie: no hay solicitud cruzada que falsificar
        .csrf(c -> c.disable())
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(r -> {
          // Lo reenviado dentro del servicio ya pasó por estas reglas
          r.dispatcherTypeMatchers(DispatcherType.FORWARD, DispatcherType.ERROR).permitAll();
          r.requestMatchers("/actuator/health/**", "/v3/api-docs/**").permitAll();
          p.publicas().forEach(ruta -> r.requestMatchers(metodo(ruta), patron(ruta)).permitAll());
          p.sinRol().forEach(ruta -> r.requestMatchers(metodo(ruta), patron(ruta)).authenticated());
          r.anyRequest().hasAnyRole(Roles.TODOS);
        })
        .oauth2ResourceServer(o -> o
            .jwt(j -> j.jwtAuthenticationConverter(SeguridadAutoConfig::autenticacion))
            .authenticationEntryPoint((solicitud, respuesta, e) ->
                RespuestaProblema.escribir(respuesta, json, HttpStatus.UNAUTHORIZED, "Tu sesión no es válida o venció. Inicia sesión de nuevo.")))
        .exceptionHandling(e -> e
            .authenticationEntryPoint((solicitud, respuesta, ex) ->
                RespuestaProblema.escribir(respuesta, json, HttpStatus.UNAUTHORIZED, "Inicia sesión para continuar."))
            .accessDeniedHandler((solicitud, respuesta, ex) ->
                RespuestaProblema.escribir(respuesta, json, HttpStatus.FORBIDDEN, "Tu rol no permite esta operación.")))
        .addFilterAfter((solicitud, respuesta, cadena) -> {
          // En los registros se identifica al usuario por su número, sin datos personales (RNF-004)
          UsuarioActual.siHay().ifPresent(u -> {
            MDC.put("usuario", String.valueOf(u.id()));
            solicitud.setAttribute(RegistroDeSolicitudes.USUARIO, String.valueOf(u.id()));
          });
          try {
            cadena.doFilter(solicitud, respuesta);
          } finally {
            MDC.remove("usuario");
          }
        }, BearerTokenAuthenticationFilter.class)
        .build();
  }

  private static HttpMethod metodo(String ruta) {
    return HttpMethod.valueOf(ruta.strip().split("\\s+")[0]);
  }

  private static String patron(String ruta) {
    return ruta.strip().split("\\s+")[1];
  }

  private static JwtAuthenticationToken autenticacion(Jwt t) {
    String rol = t.getClaimAsString(UsuarioActual.Claims.ROL);
    return new JwtAuthenticationToken(t, rol == null ? List.of() : List.of(new SimpleGrantedAuthority("ROLE_" + rol)), t.getSubject());
  }
}
