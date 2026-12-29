package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.Infraestructura;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import ec.edu.uteq.sgac.comun.pruebas.ServicioDePrueba;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Base de las pruebas de integración: el servicio completo con PostgreSQL y RabbitMQ reales, y Acceso simulado. */
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.retry.initial-interval=50ms")
@AutoConfigureMockMvc
@Import(Infraestructura.class)
public abstract class PruebaDeConcurso {
  protected static final ServicioDePrueba ACCESO = new ServicioDePrueba();
  protected static final JdbcClient PROPIETARIO = Infraestructura.propietario();
  protected static final LocalDate HOY = LocalDate.now();
  protected static final byte[] PDF = "%PDF-1.7 bases de prueba".getBytes(StandardCharsets.US_ASCII);
  private static final AtomicInteger NUMERO = new AtomicInteger(1000);

  @Autowired protected MockMvc mvc;
  @Autowired protected JsonMapper json;

  @DynamicPropertySource
  static void entorno(DynamicPropertyRegistry r) {
    r.add("sgac.acceso.url", ACCESO::url);
    r.add("sgac.acceso.espera", () -> "500ms");
    r.add("sgac.concurso.archivos", () -> Path.of("target", "archivos-de-prueba").toAbsolutePath().toString());
  }

  /** El reglamento se instala en borrador. Las pruebas lo activan con una resolución ficticia. */
  @BeforeEach
  void activarReglamento() {
    PROPIETARIO.sql("""
        WITH r AS (INSERT INTO soporte.resolucion (organo, numero, fecha) SELECT 'Órgano de prueba', 'PRUEBA-1', '2026-01-05'
                    WHERE EXISTS (SELECT 1 FROM normativa.version_normativa WHERE id_version = 1 AND estado = 'BORRADOR') RETURNING id_resolucion)
        UPDATE normativa.version_normativa v SET estado = 'VIGENTE', vigente_desde = '2026-01-05', id_resolucion = r.id_resolucion FROM r WHERE v.id_version = 1""").update();
  }

  protected static int numero() {
    return NUMERO.incrementAndGet();
  }

  // --- Copias, como las dejan los eventos de Acceso ---

  protected int persona(String rol, Integer carrera) {
    int id = numero();
    PROPIETARIO.sql("INSERT INTO seguridad.usuario VALUES (:id, 'Ing.', :nombres, :apellidos, :correo, 'ACTIVO', 1)")
        .param("id", id).param("nombres", "Nombre" + id).param("apellidos", "Apellido" + id).param("correo", "p" + id + "@uteq.edu.ec").update();
    PROPIETARIO.sql("INSERT INTO seguridad.usuario_rol VALUES (:id, :id, (SELECT id_rol FROM seguridad.rol WHERE codigo = :rol), NULL, :carrera, '2026-01-01', NULL, 1)")
        .param("id", id).param("rol", rol).param("carrera", carrera).update();
    return id;
  }

  protected int docente() {
    int id = persona("DOCENTE", null);
    PROPIETARIO.sql("INSERT INTO academico.docente VALUES (:id, 1, true, 1)").param("id", id).update();
    return id;
  }

  protected int carrera() {
    int id = numero();
    PROPIETARIO.sql("INSERT INTO academico.carrera VALUES (:id, 1, :codigo, :nombre, true, 1)").param("id", id).param("codigo", "C" + id).param("nombre", "Carrera " + id).update();
    return id;
  }

  protected int periodo() {
    int id = numero();
    PROPIETARIO.sql("INSERT INTO academico.periodo_academico VALUES (:id, :nombre, :inicio, :fin, false, 1)")
        .param("id", id).param("nombre", "Período " + id).param("inicio", HOY.minusMonths(1)).param("fin", HOY.plusMonths(4)).update();
    return id;
  }

  protected int asignatura(int carrera) {
    int id = numero();
    PROPIETARIO.sql("INSERT INTO academico.asignatura VALUES (:id, :carrera, :codigo, :nombre, 3, true, 1)")
        .param("id", id).param("carrera", carrera).param("codigo", "A" + id).param("nombre", "Asignatura " + id).update();
    return id;
  }

  protected void responsable(int asignatura, int periodo, int docente) {
    PROPIETARIO.sql("INSERT INTO academico.responsable_asignatura VALUES (:id, :asignatura, :periodo, :docente, 1)")
        .param("id", numero()).param("asignatura", asignatura).param("periodo", periodo).param("docente", docente).update();
  }

  protected String coordinador(int carrera) {
    return LlavesDePrueba.token(persona("COORDINADOR", carrera), "COORDINADOR", c -> c.claim("carrera", carrera));
  }

  // --- Solicitudes ---

  public record Respuesta(int estado, JsonNode cuerpo, MockHttpServletResponse original) {
    public String error(String campo) {
      return cuerpo.path("errores").path(campo).asString("");
    }

    public String detalle() {
      return cuerpo.path("detail").asString("");
    }
  }

  protected Respuesta pedir(HttpMethod metodo, String ruta, String token, Object cuerpo) {
    var s = MockMvcRequestBuilders.request(metodo, ruta).characterEncoding("UTF-8");
    if (cuerpo != null) s.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo));
    return ejecutar(s, token);
  }

  protected Respuesta subirBases(int id, String token, String nombre, byte[] contenido) {
    var s = MockMvcRequestBuilders.multipart(HttpMethod.PUT, "/api/v1/convocatorias/" + id + "/bases").file(new MockMultipartFile("archivo", nombre, "application/pdf", contenido));
    return ejecutar(s, token);
  }

  private Respuesta ejecutar(AbstractMockHttpServletRequestBuilder<?> s, String token) {
    try {
      if (token != null) s.header("Authorization", "Bearer " + token);
      var r = mvc.perform(s).andReturn().getResponse();
      byte[] b = r.getContentAsByteArray();
      boolean esJson = b.length > 0 && String.valueOf(r.getContentType()).contains("json");
      return new Respuesta(r.getStatus(), json.readTree(esJson ? b : "{}".getBytes(StandardCharsets.US_ASCII)), r);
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
}
