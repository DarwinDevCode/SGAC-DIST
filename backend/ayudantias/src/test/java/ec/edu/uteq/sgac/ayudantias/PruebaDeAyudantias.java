package ec.edu.uteq.sgac.ayudantias;

import ec.edu.uteq.sgac.comun.pruebas.Infraestructura;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Base de las pruebas de la API: el servicio completo con PostgreSQL y RabbitMQ reales. Los datos quedan como los dejan los eventos. */
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.retry.initial-interval=50ms")
@AutoConfigureMockMvc
@Import(Infraestructura.class)
abstract class PruebaDeAyudantias {
  protected static final JdbcClient PROPIETARIO = Infraestructura.propietario();
  protected static final LocalDate HOY = LocalDate.now();
  protected static final String RUTA = "/api/v1/ayudantias";
  private static final Path ARCHIVOS = Path.of("target", "archivos-de-prueba");
  private static final AtomicInteger NUMERO = new AtomicInteger(500000);

  @DynamicPropertySource
  static void archivos(DynamicPropertyRegistry r) {
    r.add("sgac.archivos", () -> ARCHIVOS.toAbsolutePath().toString());
  }

  @Autowired protected MockMvc mvc;
  @Autowired protected JsonMapper json;

  protected static int numero() {
    return NUMERO.incrementAndGet();
  }

  protected static void sql(String sentencia, Object... valores) {
    PROPIETARIO.sql(sentencia.formatted(valores)).update();
  }

  protected int persona() {
    int id = numero();
    sql("INSERT INTO seguridad.usuario VALUES (%1$d, 'Ing.', 'Nombre%1$d', 'Apellido%1$d', 'p%1$d@uteq.edu.ec', 'ACTIVO', 1)", id);
    return id;
  }

  protected int docente(int unidad) {
    int id = persona();
    sql("INSERT INTO academico.docente VALUES (%d, %d, true, 1)", id, unidad);
    return id;
  }

  protected int estudiante() {
    int id = persona();
    sql("INSERT INTO academico.estudiante VALUES (%d, NULL, 1)", id);
    return id;
  }

  protected int carrera(int unidad) {
    int id = numero();
    sql("INSERT INTO academico.unidad_academica VALUES (%d, 'Facultad', true, 1) ON CONFLICT DO NOTHING", unidad);
    sql("INSERT INTO academico.carrera VALUES (%1$d, %2$d, 'C%1$d', 'Carrera %1$d', true, 1)", id, unidad);
    return id;
  }

  protected int periodo(LocalDate desde, LocalDate hasta) {
    int id = numero();
    sql("INSERT INTO academico.periodo_academico VALUES (%1$d, 'Período %1$d', '%2$s', '%3$s', false, 1)", id, desde, hasta);
    return id;
  }

  /** Docencia de 5 a 10 horas y práctica laboral de 5 a 20, con una ayudantía por período. Devuelve su identificador; las modalidades son ese y el siguiente. */
  protected int version() {
    int id = numero();
    int practica = numero();
    sql("INSERT INTO normativa.version_normativa VALUES (%d, 'Reglamento', 25, 1, 'MENSUAL', 2, 1)", id);
    sql("INSERT INTO normativa.modalidad VALUES (%d, %d, 'Docencia', 5, 10, false, 1), (%d, %d, 'Práctica laboral', 5, 20, true, 1)", id, id, practica, id);
    return id;
  }

  protected int convocatoria(int carrera, int periodo, int version) {
    int id = numero();
    sql("INSERT INTO seleccion.convocatoria VALUES (%1$d, %2$d, %3$d, %4$d, 'Convocatoria %1$d', 'RESULTADOS_PUBLICADOS', 1)", id, periodo, carrera, version);
    return id;
  }

  protected int oferta(int convocatoria, int asignatura, int modalidad, int cupos) {
    int id = numero();
    sql("INSERT INTO seleccion.oferta VALUES (%d, %d, %d, %d, 6.5, %d, 'CONSOLIDADA', 1)", id, convocatoria, asignatura, modalidad, cupos);
    return id;
  }

  protected int asignatura(int carrera) {
    int id = numero();
    sql("INSERT INTO academico.asignatura VALUES (%1$d, %2$d, 'A%1$d', 'Asignatura %1$d', 3, true, 1)", id, carrera);
    return id;
  }

  protected int postulacion(int oferta, int estudiante, String estado, int posicion) {
    int id = numero();
    sql("INSERT INTO seleccion.postulacion VALUES (%d, %d, %d, false, '%s', 1)", id, oferta, estudiante, estado);
    sql("INSERT INTO seleccion.resultado VALUES (%d, %d, %d, 1)", id, 36 - posicion, posicion);
    return id;
  }

  /** Ayudantía activa de 6,5 horas semanales, con la planificación y las actividades por registrar. */
  protected int ayudantia(int postulacion, int modalidad, int docente, LocalDate inicio) {
    return PROPIETARIO.sql("""
        WITH a AS (INSERT INTO ayudantia.ayudantia (id_postulacion, id_modalidad, horas_semanales, fecha_inicio, id_designada_por) VALUES (:p, :m, 6.5, :inicio, :docente) RETURNING id_ayudantia)
        INSERT INTO ayudantia.asignacion_docente (id_ayudantia, id_docente, desde) SELECT id_ayudantia, :docente, :inicio FROM a RETURNING id_ayudantia""")
        .param("p", postulacion).param("m", modalidad).param("inicio", inicio).param("docente", docente).query(Integer.class).single();
  }

  protected static long archivosEn(String carpeta) {
    Path ruta = ARCHIVOS.resolve(carpeta);
    if (!Files.exists(ruta)) return 0;
    try (var s = Files.list(ruta)) {
      return s.count();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  protected String coordinador(int carrera) {
    return LlavesDePrueba.token(persona(), "COORDINADOR", c -> c.claim("carrera", carrera));
  }

  record Respuesta(int estado, JsonNode cuerpo) {
    String error(String campo) {
      return cuerpo.path("errores").path(campo).asString("");
    }

    String detalle() {
      return cuerpo.path("detail").asString("");
    }
  }

  protected Respuesta obtener(String ruta, String token) {
    return pedir(HttpMethod.GET, ruta, token, null);
  }

  protected Respuesta enviar(String ruta, String token, Object cuerpo) {
    return pedir(HttpMethod.POST, ruta, token, cuerpo);
  }

  protected Respuesta reemplazar(String ruta, String token, Object cuerpo) {
    return pedir(HttpMethod.PUT, ruta, token, cuerpo);
  }

  protected Respuesta borrar(String ruta, String token) {
    return pedir(HttpMethod.DELETE, ruta, token, null);
  }

  record Archivo(String nombre, byte[] contenido) {}

  protected Respuesta conArchivos(HttpMethod metodo, String ruta, String token, Object datos, List<Archivo> archivos) {
    var s = MockMvcRequestBuilders.multipart(metodo, ruta);
    s.file(new MockMultipartFile("datos", "", "application/json", json.writeValueAsBytes(datos)));
    archivos.forEach(a -> s.file(new MockMultipartFile("archivos", a.nombre(), "application/octet-stream", a.contenido())));
    return ejecutar(s, token);
  }

  /** Un solo archivo, o ninguno si es nulo. */
  protected Respuesta conArchivo(String ruta, String token, Object datos, Archivo archivo) {
    var s = MockMvcRequestBuilders.multipart(HttpMethod.POST, ruta);
    s.file(new MockMultipartFile("datos", "", "application/json", json.writeValueAsBytes(datos)));
    if (archivo != null) s.file(new MockMultipartFile("archivo", archivo.nombre(), "application/octet-stream", archivo.contenido()));
    return ejecutar(s, token);
  }

  private Respuesta pedir(HttpMethod metodo, String ruta, String token, Object cuerpo) {
    var s = MockMvcRequestBuilders.request(metodo, ruta).characterEncoding("UTF-8");
    if (cuerpo != null) s.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo));
    return ejecutar(s, token);
  }

  private Respuesta ejecutar(AbstractMockHttpServletRequestBuilder<?> s, String token) {
    try {
      if (token != null) s.header("Authorization", "Bearer " + token);
      var r = mvc.perform(s).andReturn().getResponse();
      byte[] b = r.getContentAsByteArray();
      return new Respuesta(r.getStatus(), json.readTree(b.length > 0 && String.valueOf(r.getContentType()).contains("json") ? b : "{}".getBytes(StandardCharsets.US_ASCII)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
