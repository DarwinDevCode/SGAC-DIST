package ec.edu.uteq.sgac.acceso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.Infraestructura;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import ec.edu.uteq.sgac.comun.pruebas.ServicioDePrueba;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Base de las pruebas de integración: el servicio completo con PostgreSQL y RabbitMQ reales. */
@SpringBootTest(properties = {
    "sgac.acceso.administrador.correo=" + PruebaDeAcceso.CORREO_ADMIN, "sgac.acceso.administrador.cedula=0900000001",
    "sgac.acceso.administrador.clave=" + PruebaDeAcceso.CLAVE_ADMIN})
@AutoConfigureMockMvc
@Import(Infraestructura.class)
public abstract class PruebaDeAcceso {
  protected static final String CORREO_ADMIN = "admin.pruebas@uteq.edu.ec";
  protected static final String CLAVE_ADMIN = "inicial-de-pruebas";
  protected static final String CLAVE = "clave-de-pruebas";
  protected static final ServicioDePrueba CONCURSO = new ServicioDePrueba();
  protected static final JdbcClient PROPIETARIO = Infraestructura.propietario();
  private static final AtomicInteger NUMERO = new AtomicInteger(100);

  @Autowired protected MockMvc mvc;
  @Autowired protected JsonMapper json;
  protected String admin;

  @DynamicPropertySource
  static void concurso(DynamicPropertyRegistry r) {
    r.add("sgac.concurso.url", CONCURSO::url);
    r.add("sgac.concurso.espera", () -> "500ms");
  }

  @BeforeEach
  void prepararAdministrador() {
    admin = LlavesDePrueba.token(idDe(CORREO_ADMIN), "ADMINISTRADOR");
  }

  public record Respuesta(int estado, JsonNode cuerpo, MockHttpServletResponse original) {
    public String texto(String campo) {
      return cuerpo.path(campo).asString();
    }

    public String error(String campo) {
      return cuerpo.path("errores").path(campo).asString("");
    }
  }

  protected Respuesta pedir(HttpMethod metodo, String ruta, String token, Object cuerpo, Cookie... cookies) {
    try {
      var s = MockMvcRequestBuilders.request(metodo, ruta).characterEncoding("UTF-8");
      if (token != null) s.header("Authorization", "Bearer " + token);
      if (cuerpo != null) s.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo));
      if (cookies.length > 0) s.cookie(cookies);
      var r = mvc.perform(s).andReturn().getResponse();
      byte[] b = r.getContentAsByteArray();
      return new Respuesta(r.getStatus(), json.readTree(b.length == 0 ? "{}".getBytes() : b), r);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  protected Respuesta obtener(String ruta, String token) {
    return pedir(HttpMethod.GET, ruta, token, null);
  }

  protected Respuesta enviar(String ruta, String token, Object cuerpo) {
    return pedir(HttpMethod.POST, ruta, token, cuerpo);
  }

  protected Respuesta cambiar(String ruta, String token, Object cuerpo) {
    return pedir(HttpMethod.PUT, ruta, token, cuerpo);
  }

  protected static int numero() {
    return NUMERO.incrementAndGet();
  }

  protected static int idDe(String correo) {
    return PROPIETARIO.sql("SELECT id_usuario FROM seguridad.usuario WHERE correo = :c").param("c", correo).query(Integer.class).single();
  }

  /** Registra un estudiante nuevo por la API pública y devuelve su correo. */
  protected String estudiante() {
    int n = numero();
    String correo = "estudiante" + n + "@uteq.edu.ec";
    var r = enviar("/api/v1/cuentas/estudiantes", null, Map.of("cedula", "12000" + n, "nombres", "Nombre " + n, "apellidos", "Apellido " + n,
        "correo", correo, "clave", CLAVE, "confirmacion", CLAVE));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    return correo;
  }

  protected int unidad() {
    return enviar("/api/v1/unidades", admin, Map.of("nombre", "Unidad " + numero())).cuerpo().get("id").asInt();
  }

  protected int carrera(int unidad) {
    int n = numero();
    return enviar("/api/v1/carreras", admin, Map.of("idUnidad", unidad, "codigo", "C" + n, "nombre", "Carrera " + n)).cuerpo().get("id").asInt();
  }

  protected Respuesta ingresar(String correo, String clave) {
    return enviar("/api/v1/sesion", null, Map.of("correo", correo, "clave", clave));
  }
}
