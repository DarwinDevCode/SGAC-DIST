package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.comun.pruebas.Infraestructura;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import ec.edu.uteq.sgac.comun.pruebas.ServicioDePrueba;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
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
import tools.jackson.databind.node.ObjectNode;

/** Base de las pruebas de integración: el servicio completo con PostgreSQL y RabbitMQ reales, y Acceso simulado. */
@SpringBootTest(properties = {"spring.rabbitmq.listener.simple.retry.initial-interval=50ms", "sgac.concurso.vigilancia=1h"})
@AutoConfigureMockMvc
@Import(Infraestructura.class)
public abstract class PruebaDeConcurso {
  protected static final ServicioDePrueba ACCESO = new ServicioDePrueba();
  protected static final ServicioDePrueba AVISOS = new ServicioDePrueba();
  protected static final JdbcClient PROPIETARIO = Infraestructura.propietario();
  protected static final LocalDate HOY = LocalDate.now();
  protected static final byte[] PDF = "%PDF-1.7 bases de prueba".getBytes(StandardCharsets.US_ASCII);
  private static final AtomicInteger NUMERO = new AtomicInteger(1000);

  @Autowired protected MockMvc mvc;
  @Autowired protected JsonMapper json;
  @Autowired protected RabbitTemplate rabbit;

  @DynamicPropertySource
  static void entorno(DynamicPropertyRegistry r) {
    r.add("sgac.acceso.url", ACCESO::url);
    r.add("sgac.avisos.url", AVISOS::url);
    r.add("sgac.ayudantias.url", ACCESO::url);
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
    PROPIETARIO.sql("INSERT INTO academico.unidad_academica VALUES (1, 'Facultad de prueba', true, 1) ON CONFLICT DO NOTHING").update();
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

  protected int estudiante(Integer carrera) {
    int id = persona("ESTUDIANTE", null);
    PROPIETARIO.sql("INSERT INTO academico.estudiante VALUES (:id, :carrera, 1)").param("id", id).param("carrera", carrera).update();
    return id;
  }

  protected String coordinador(int carrera) {
    return LlavesDePrueba.token(persona("COORDINADOR", carrera), "COORDINADOR", c -> c.claim("carrera", carrera));
  }

  // --- Convocatorias ---

  protected static int modalidad(String nombre) {
    return PROPIETARIO.sql("SELECT id_modalidad FROM normativa.modalidad WHERE id_version = 1 AND nombre = :n").param("n", nombre).query(Integer.class).single();
  }

  protected static Map<String, Object> oferta(int asignatura) {
    return new HashMap<>(Map.of("idAsignatura", asignatura, "idModalidad", modalidad("Docencia"), "horasSemanales", 5, "cupos", 1));
  }

  /** Último día de una inscripción que empieza en esa fecha. Se cuenta aparte del servicio, para poder comprobarlo. */
  protected static LocalDate cierre(LocalDate desde) {
    int plazo = PROPIETARIO.sql("SELECT dias_inscripcion FROM normativa.version_normativa WHERE id_version = 1").query(Integer.class).single();
    LocalDate dia = desde.minusDays(1);
    for (int contados = 0; contados < plazo; ) {
      dia = dia.plusDays(1);
      boolean feriado = PROPIETARIO.sql("SELECT EXISTS (SELECT 1 FROM normativa.dia_no_laborable WHERE :dia::date BETWEEN fecha_inicio AND fecha_fin)").param("dia", dia).query(Boolean.class).single();
      if (dia.getDayOfWeek().getValue() < 6 && !feriado) contados++;
    }
    return dia;
  }

  /** Edición con todo lo necesario para publicar, salvo las bases. */
  protected static Map<String, Object> edicion(int periodo, int... asignaturas) {
    List<Map<String, Object>> ofertas = new ArrayList<>();
    for (int a : asignaturas) ofertas.add(oferta(a));
    return new HashMap<>(Map.of("tipo", "ORDINARIA", "idPeriodo", periodo, "inscripcionDesde", HOY.toString(), "inscripcionHasta", cierre(HOY).toString(),
        "oposicionPrevista", HOY.plusDays(20).toString(), "ofertas", ofertas, "calendario", List.of(), "revision", 0));
  }

  protected static Map<String, Object> con(Map<String, Object> d, String campo, Object valor) {
    Map<String, Object> copia = new HashMap<>(d);
    copia.put(campo, valor);
    return copia;
  }

  /** Crea un borrador con bases y devuelve su detalle. */
  protected JsonNode borradorCompleto(String token, int periodo, int... asignaturas) {
    var r = enviar("/api/v1/convocatorias", token, edicion(periodo, asignaturas));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    var b = subirBases(r.cuerpo().get("id").asInt(), token, "bases.pdf", PDF);
    assertThat(b.estado()).as(b.cuerpo().toString()).isEqualTo(200);
    return b.cuerpo();
  }

  protected JsonNode publicada(String token, int periodo, int... asignaturas) {
    JsonNode b = borradorCompleto(token, periodo, asignaturas);
    var r = enviar("/api/v1/convocatorias/" + b.get("id").asInt() + "/publicacion", token, con(edicion(periodo, asignaturas), "revision", b.get("revision").asInt()));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    return r.cuerpo();
  }

  /** Cambia lo que el sistema no permite, para situar una prueba en otro momento. Los disparadores se omiten solo en esta transacción. */
  protected static void forzar(String sentencia) {
    PROPIETARIO.sql("BEGIN; SET LOCAL session_replication_role = replica; " + sentencia + "; COMMIT").update();
  }

  protected static long archivosEn(String carpeta) {
    Path raiz = Path.of("target", "archivos-de-prueba", carpeta);
    if (!Files.exists(raiz)) return 0;
    try (var s = Files.list(raiz)) {
      return s.count();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  // --- Eventos de Acceso ---

  protected static Map<String, Object> datosDeAsignatura(int id, int carrera, String nombre) {
    return Map.of("idAsignatura", id, "idCarrera", carrera, "codigo", "A", "nombre", nombre, "nivel", 3, "activo", true);
  }

  protected ObjectNode cuenta(int id, String nombres) {
    ObjectNode d = (ObjectNode) json.readTree(Contratos.leer("eventos/cuenta.actualizada.v1.json")).get("datos");
    d.put("idUsuario", id).put("nombres", nombres);
    d.get("roles").forEach(r -> ((ObjectNode) r).put("idUsuarioRol", numero()));
    return d;
  }

  protected void publicarCuenta(int id, long secuencia, String nombres) {
    enviarEvento(Topologia.CUENTA_ACTUALIZADA, secuencia, cuenta(id, nombres));
  }

  protected void publicar(String catalogo, long secuencia, Map<String, Object> registro) {
    enviarEvento(Topologia.CATALOGO_ACTUALIZADO, secuencia, json.valueToTree(Map.of("catalogo", catalogo, "registro", registro)));
  }

  /** La cola se atiende en orden: cuando llega este evento, los anteriores ya se trataron. */
  protected void testigo() {
    int id = numero();
    publicarCuenta(id, 1, "Testigo");
    await().atMost(Duration.ofSeconds(10)).until(() -> PROPIETARIO.sql("SELECT EXISTS (SELECT 1 FROM seguridad.usuario WHERE id_usuario = :id)").param("id", id).query(Boolean.class).single());
  }

  private void enviarEvento(String tipo, long secuencia, JsonNode datos) {
    enviarEvento(UUID.randomUUID(), tipo, secuencia, datos);
  }

  protected void enviarEvento(UUID id, String tipo, long secuencia, JsonNode datos) {
    ObjectNode e = (ObjectNode) json.readTree(Contratos.leer("eventos/cuenta.actualizada.v1.json"));
    e.put("idEvento", id.toString()).put("tipo", tipo).put("secuencia", secuencia).set("datos", datos);
    rabbit.send(Topologia.INTERCAMBIO, tipo, MessageBuilder.withBody(e.toString().getBytes(StandardCharsets.UTF_8)).build());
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
    if (cuerpo != null) s.contentType(MediaType.APPLICATION_JSON).content(cuerpo instanceof String texto ? texto : json.writeValueAsString(cuerpo));
    return ejecutar(s, token);
  }

  protected Respuesta subirBases(int id, String token, String nombre, byte[] contenido) {
    var s = MockMvcRequestBuilders.multipart(HttpMethod.PUT, "/api/v1/convocatorias/" + id + "/bases").file(new MockMultipartFile("archivo", nombre, "application/pdf", contenido));
    return ejecutar(s, token);
  }

  protected Respuesta ejecutar(AbstractMockHttpServletRequestBuilder<?> s, String token) {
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
