package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/** CU-16 y CU-17: postular y consultar el estado (RF-011 a RF-013, RF-017). */
class PostulacionesTest extends PruebaDeConcurso {
  private static final String RUTA = "/api/v1/postulaciones";
  private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0};
  private int carrera;
  private int convocatoria;
  private int oferta;
  private int estudiante;
  private String token;

  /** Tipo de documento, nombre del archivo y contenido. */
  private record Archivo(int tipo, String nombre, byte[] contenido) {}

  @BeforeEach
  void convocatoriaAbierta() {
    carrera = carrera();
    int periodo = periodo();
    int[] asignaturas = {asignatura(carrera), asignatura(carrera)};
    for (int a : asignaturas) responsable(a, periodo, docente());
    var c = publicada(coordinador(carrera), periodo, asignaturas);
    convocatoria = c.get("id").asInt();
    oferta = c.get("ofertas").get(0).get("id").asInt();
    estudiante = estudiante(carrera);
    token = LlavesDePrueba.token(estudiante, "ESTUDIANTE");
  }

  @Test
  @DisplayName("Registra la postulación completa, con sus datos declarados, sus documentos y la fecha de envío")
  void postular() {
    assertThat(condiciones().get("motivo").isNull()).isTrue();
    assertThat(condiciones().get("idCarrera").asInt()).isEqualTo(carrera);
    var archivos = documentos();
    archivos.set(1, new Archivo(archivos.get(1).tipo(), "sanción.png", PNG));
    var r = postular(token, datos(), archivos);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    var p = r.cuerpo();
    assertThat(p.get("estado").asString()).isEqualTo("ENVIADA");
    assertThat(p.get("enviadaEn").asString()).isNotEmpty();
    assertThat(p.get("declarados").get("calificacion").asDouble()).isEqualTo(9.35);
    assertThat(p.get("documentos").size()).isEqualTo(3);
    assertThat(p.get("documentos").get(0).get("estado").asString()).isEqualTo("PENDIENTE");
    assertThat(p.get("historial").size()).isOne();
    assertThat(p.get("historial").get(0).get("estado").asString()).isEqualTo("ENVIADA");

    var png = p.get("documentos").get(1);
    assertThat(png.get("nombre").asString()).isEqualTo("sanción.png");
    var descarga = obtener(RUTA + "/" + p.get("id").asInt() + "/documentos/" + png.get("id").asInt(), token).original();
    assertThat(descarga.getContentAsByteArray()).isEqualTo(PNG);
    assertThat(descarga.getContentType()).isEqualTo("image/png");
    assertThat(condiciones().get("idPostulacion").asInt()).isEqualTo(p.get("id").asInt());
    assertThat(condiciones().get("motivo").asString()).isEqualTo("Ya tienes una postulación en esta convocatoria.");
  }

  @Test
  @DisplayName("RN-04: con varios envíos simultáneos queda una sola postulación y se conserva la primera")
  void simultaneas() {
    var estados = IntStream.range(0, 6).mapToObj(i -> CompletableFuture.supplyAsync(() -> postular(token, datos(), documentos()).estado()))
        .toList().stream().map(CompletableFuture::join).toList();
    assertThat(estados).containsOnlyOnce(201);
    assertThat(estados.stream().filter(e -> e == 409)).hasSize(5);
    assertThat(obtener(RUTA, token).cuerpo().get("total").asInt()).isOne();
  }

  @Test
  @DisplayName("RN-01: no se postula antes ni después del plazo, ni a una convocatoria sin publicar o una asignatura retirada")
  void fueraDePlazo() {
    fechas(HOY.plusDays(2) + "", HOY.plusDays(8) + "");
    assertThat(postular(token, datos(), documentos()).detalle()).startsWith("La inscripción empieza el ");
    fechas(HOY.minusDays(8) + "", HOY.minusDays(1) + "");
    var r = postular(token, datos(), documentos());
    assertThat(r.estado()).isEqualTo(409);
    assertThat(r.detalle()).startsWith("La inscripción terminó el ").isEqualTo(condiciones().get("motivo").asString());
    fechas(HOY + "", HOY + "");
    assertThat(condiciones().get("motivo").isNull()).as("el último día todavía se admite").isTrue();

    forzar("UPDATE seleccion.convocatoria SET estado = 'BORRADOR' WHERE id_convocatoria = " + convocatoria);
    assertThat(postular(token, datos(), documentos()).estado()).isEqualTo(404);
    assertThat(obtener(RUTA + "/condiciones?idConvocatoria=" + convocatoria, token).estado()).isEqualTo(404);
    forzar("UPDATE seleccion.convocatoria SET estado = 'PUBLICADA' WHERE id_convocatoria = " + convocatoria);
    forzar("WITH m AS (INSERT INTO seleccion.modificacion_convocatoria (id_convocatoria, tipo, motivo, id_autor) VALUES (%d, 'RETIRO', 'Prueba', %d) RETURNING id_modificacion) "
        .formatted(convocatoria, estudiante) + "UPDATE seleccion.oferta SET estado = 'RETIRADA', id_modificacion_retiro = m.id_modificacion FROM m WHERE id_oferta = " + oferta);
    assertThat(postular(token, datos(), documentos()).detalle()).isEqualTo("La asignatura ya no forma parte de la convocatoria.");
  }

  @Test
  @DisplayName("RN-05: quien perdió una ayudantía no puede volver a postular")
  void inhabilitado() {
    int anterior = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    forzar("UPDATE seleccion.postulacion SET estado = 'GANADORA' WHERE id_postulacion = " + anterior);
    int ayudantia = numero();
    PROPIETARIO.sql("INSERT INTO ayudantia.ayudantia VALUES (:id, :postulacion, 'TERMINADA_PERDIDA', 1)").param("id", ayudantia).param("postulacion", anterior).update();
    PROPIETARIO.sql("INSERT INTO ayudantia.terminacion VALUES (:id, (SELECT min(id_causal) FROM normativa.causal_terminacion WHERE tipo = 'PERDIDA'), :fecha, 1)")
        .param("id", ayudantia).param("fecha", HOY).update();
    int periodo = periodo();
    int asignatura = asignatura(carrera);
    responsable(asignatura, periodo, docente());
    var otra = publicada(coordinador(carrera), periodo, asignatura);
    var r = postular(token, con(datos(), "idOferta", otra.get("ofertas").get(0).get("id").asInt()), documentos());
    assertThat(r.estado()).isEqualTo(409);
    assertThat(r.detalle()).contains("perdiste una ayudantía");
  }

  @Test
  @DisplayName("Rechaza datos fuera de rango y documentos que faltan, y lo informa a la vez")
  void datosInvalidos() {
    var d = datos();
    d.putAll(Map.of("semestre", 13, "porcentajeMalla", 100.5, "calificacion", 9.355, "horasDisponibles", 0, "idCarrera", 999_999));
    var solo = documentos().subList(0, 1);
    var r = postular(token, d, solo);
    assertThat(r.estado()).isEqualTo(400);
    var obligatorios = documentos();
    assertThat(r.cuerpo().get("errores").propertyNames()).containsExactlyInAnyOrder("semestre", "porcentajeMalla", "calificacion", "horasDisponibles", "idCarrera",
        "documentos[" + obligatorios.get(1).tipo() + "]", "documentos[" + obligatorios.get(2).tipo() + "]");
    var repetidos = List.of(obligatorios.get(0), obligatorios.get(0));
    assertThat(postular(token, datos(), repetidos).error("documentos")).isNotEmpty();
    assertThat(postular(token, datos(), List.of(new Archivo(999_999, "x.pdf", PDF))).error("documentos")).isNotEmpty();
  }

  @Test
  @DisplayName("Rechaza un archivo con extensión falsa o demasiado grande, y no guarda nada de la postulación")
  void archivosInvalidos() {
    long antes = archivosEn("postulaciones");
    int tipo = documentos().get(2).tipo();
    byte[] grande = new byte[5 * 1024 * 1024 + 1];
    System.arraycopy(PDF, 0, grande, 0, PDF.length);
    Map<Archivo, String> casos = new LinkedHashMap<>();
    casos.put(new Archivo(tipo, "record.pdf", "MZ programa".getBytes(StandardCharsets.US_ASCII)), "no es un");
    casos.put(new Archivo(tipo, "record.pdf", PNG), "no corresponde a su extensión");
    casos.put(new Archivo(tipo, "record.exe", PDF), "no corresponde a su extensión");
    casos.put(new Archivo(tipo, "record.pdf", grande), "5 MB");
    casos.put(new Archivo(tipo, "record.pdf", new byte[0]), "vacío");
    casos.forEach((archivo, mensaje) -> {
      var archivos = documentos();
      archivos.set(2, archivo);
      var r = postular(token, datos(), archivos);
      assertThat(r.estado()).isEqualTo(400);
      assertThat(r.error("documentos[" + tipo + "]")).contains(mensaje);
    });
    assertThat(archivosEn("postulaciones")).as("los documentos válidos tampoco quedan").isEqualTo(antes);
    assertThat(obtener(RUTA, token).cuerpo().get("total").asInt()).isZero();
  }

  @Test
  @DisplayName("Una modalidad de práctica laboral exige sus requisitos aunque no se declare")
  void practicaLaboral() {
    forzar("UPDATE seleccion.oferta SET id_modalidad = " + modalidad("Práctica laboral") + " WHERE id_oferta = " + oferta);
    assertThat(postular(token, datos(), documentos()).cuerpo().get("declarados").get("practicaLaboral").asBoolean()).isTrue();
  }

  @Test
  @DisplayName("RNF-004: solo su dueño ve una postulación; otros roles no usan estas operaciones")
  void permisos() {
    var p = postular(token, datos(), documentos()).cuerpo();
    String ruta = RUTA + "/" + p.get("id").asInt();
    String documento = ruta + "/documentos/" + p.get("documentos").get(0).get("id").asInt();
    String otro = LlavesDePrueba.token(estudiante(carrera), "ESTUDIANTE");
    for (String r : List.of(ruta, documento)) assertThat(obtener(r, otro).estado()).as(r).isEqualTo(404);
    assertThat(obtener(RUTA, otro).cuerpo().get("total").asInt()).isZero();
    for (String rol : List.of("ADMINISTRADOR", "DECANO", "GESTOR_NORMATIVO")) {
      String ajeno = LlavesDePrueba.token(persona(rol, null), rol);
      for (String r : List.of(RUTA, ruta, documento)) assertThat(obtener(r, ajeno).estado()).as(rol + " " + r).isEqualTo(403);
      assertThat(postular(ajeno, datos(), documentos()).estado()).as(rol).isEqualTo(403);
    }
    assertThat(obtener(ruta, null).estado()).isEqualTo(401);
  }

  @Test
  @DisplayName("La lista propia se entrega por páginas, de la más reciente a la más antigua")
  void paginacion() {
    var primera = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    forzar("UPDATE seleccion.postulacion SET estado = 'DESISTIDA', enviada_en = enviada_en - interval '1 hour' WHERE id_postulacion = " + primera);
    var segunda = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    var pagina = obtener(RUTA + "?tamano=1", token).cuerpo();
    assertThat(pagina.get("total").asInt()).isEqualTo(2);
    assertThat(pagina.get("contenido").size()).isOne();
    assertThat(pagina.get("contenido").get(0).get("id").asInt()).isEqualTo(segunda);
    assertThat(obtener(RUTA + "?tamano=1&pagina=1", token).cuerpo().get("contenido").get(0).get("id").asInt()).isEqualTo(primera);
  }

  @Test
  @DisplayName("RF-059: se desiste antes de la citación y se puede volver a postular si la inscripción sigue abierta")
  void desistir() {
    var p = postular(token, datos(), documentos()).cuerpo();
    String ruta = RUTA + "/" + p.get("id").asInt();
    assertThat(p.get("puedeDesistir").asBoolean()).isTrue();
    assertThat(enviar(ruta + "/desistimiento", LlavesDePrueba.token(estudiante(carrera), "ESTUDIANTE"), Map.of("motivo", "")).estado()).as("de otra persona").isEqualTo(404);
    assertThat(enviar(ruta + "/desistimiento", token, Map.of("motivo", "x".repeat(501))).error("motivo")).isNotEmpty();
    var r = enviar(ruta + "/desistimiento", token, Map.of("motivo", " Conseguí un trabajo. "));
    assertThat(r.estado()).isEqualTo(200);
    assertThat(r.cuerpo().get("estado").asString()).isEqualTo("DESISTIDA");
    assertThat(r.cuerpo().get("motivoEstado").asString()).isEqualTo("Conseguí un trabajo.");
    assertThat(r.cuerpo().get("historial").get(0).get("estado").asString()).as("el cambio queda registrado").isEqualTo("DESISTIDA");
    assertThat(r.cuerpo().get("puedeDesistir").asBoolean()).isFalse();
    assertThat(enviar(ruta + "/desistimiento", token, new HashMap<>()).estado()).as("otra vez").isEqualTo(409);
    assertThat(postular(token, datos(), documentos()).estado()).as("vuelve a postular").isEqualTo(201);
  }

  @Test
  @DisplayName("RF-059: después de la citación ya no se desiste")
  void desistirCitada() {
    int id = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    forzar("UPDATE seleccion.postulacion SET estado = 'ADMITIDA' WHERE id_postulacion = " + id);
    assertThat(obtener(RUTA + "/" + id, token).cuerpo().get("puedeDesistir").asBoolean()).isTrue();
    forzar("INSERT INTO seleccion.oposicion (id_postulacion, tema, fecha_hora, lugar, id_registrado_por) VALUES (%d, 'Árboles', now() + interval '3 days', 'Aula 1', %d)".formatted(id, estudiante));
    var r = enviar(RUTA + "/" + id + "/desistimiento", token, new HashMap<>());
    assertThat(r.estado()).isEqualTo(409);
    assertThat(r.detalle()).contains("te citaron");
    assertThat(obtener(RUTA + "/" + id, token).cuerpo().get("puedeDesistir").asBoolean()).isFalse();
  }

  // --- Ayudas ---

  private Map<String, Object> datos() {
    return new HashMap<>(Map.of("idOferta", oferta, "idCarrera", carrera, "semestre", 6, "porcentajeMalla", 62.5, "calificacion", 9.35, "horasDisponibles", 8, "practicaLaboral", false));
  }

  /** Un archivo por cada documento obligatorio del reglamento. */
  private static List<Archivo> documentos() {
    var tipos = PROPIETARIO.sql("SELECT id_tipo_documento FROM normativa.tipo_documento WHERE id_version = 1 AND obligatorio ORDER BY orden").query(Integer.class).list();
    return new ArrayList<>(tipos.stream().map(t -> new Archivo(t, "documento " + t + ".pdf", PDF)).toList());
  }

  private Respuesta postular(String quien, Map<String, Object> datos, List<Archivo> archivos) {
    var s = MockMvcRequestBuilders.multipart(HttpMethod.POST, RUTA);
    var completos = con(datos, "documentos", archivos.stream().map(Archivo::tipo).toList());
    s.file(new MockMultipartFile("datos", "", "application/json", json.writeValueAsBytes(completos)));
    archivos.forEach(a -> s.file(new MockMultipartFile("archivos", a.nombre(), "application/octet-stream", a.contenido())));
    return ejecutar(s, quien);
  }

  private JsonNode condiciones() {
    return obtener(RUTA + "/condiciones?idConvocatoria=" + convocatoria, token).cuerpo();
  }

  private void fechas(String desde, String hasta) {
    forzar("UPDATE seleccion.convocatoria SET inscripcion_desde = '%s', inscripcion_hasta = '%s' WHERE id_convocatoria = %d".formatted(desde, hasta, convocatoria));
  }
}
