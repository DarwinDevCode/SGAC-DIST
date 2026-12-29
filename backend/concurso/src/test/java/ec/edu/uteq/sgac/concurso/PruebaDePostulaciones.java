package ec.edu.uteq.sgac.concurso;

import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/** Una convocatoria con la inscripción abierta y un estudiante que puede postular. */
abstract class PruebaDePostulaciones extends PruebaDeConcurso {
  protected static final String RUTA = "/api/v1/postulaciones";
  protected static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0};
  protected int carrera;
  protected int convocatoria;
  protected int oferta;
  protected int estudiante;
  protected String token;

  /** Tipo de documento, nombre del archivo y contenido. */
  protected record Archivo(int tipo, String nombre, byte[] contenido) {}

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

  // --- Ayudas ---

  protected Map<String, Object> datos() {
    return new HashMap<>(Map.of("idOferta", oferta, "idCarrera", carrera, "semestre", 6, "porcentajeMalla", 62.5, "calificacion", 9.35, "horasDisponibles", 8, "practicaLaboral", false));
  }

  /** Un archivo por cada documento obligatorio del reglamento. */
  protected static List<Archivo> documentos() {
    var tipos = PROPIETARIO.sql("SELECT id_tipo_documento FROM normativa.tipo_documento WHERE id_version = 1 AND obligatorio ORDER BY orden").query(Integer.class).list();
    return new ArrayList<>(tipos.stream().map(t -> new Archivo(t, "documento " + t + ".pdf", PDF)).toList());
  }

  protected Respuesta postular(String quien, Map<String, Object> datos, List<Archivo> archivos) {
    var s = MockMvcRequestBuilders.multipart(HttpMethod.POST, RUTA);
    var completos = con(datos, "documentos", archivos.stream().map(Archivo::tipo).toList());
    s.file(new MockMultipartFile("datos", "", "application/json", json.writeValueAsBytes(completos)));
    archivos.forEach(a -> s.file(new MockMultipartFile("archivos", a.nombre(), "application/octet-stream", a.contenido())));
    return ejecutar(s, quien);
  }

  protected JsonNode condiciones() {
    return obtener(RUTA + "/condiciones?idConvocatoria=" + convocatoria, token).cuerpo();
  }

  protected void fechas(String desde, String hasta) {
    forzar("UPDATE seleccion.convocatoria SET inscripcion_desde = '%s', inscripcion_hasta = '%s' WHERE id_convocatoria = %d".formatted(desde, hasta, convocatoria));
  }

  protected Respuesta reemplazar(String quien, int id, int documento, String nombre, byte[] contenido) {
    var s = MockMvcRequestBuilders.multipart(HttpMethod.POST, RUTA + "/" + id + "/documentos/" + documento + "/reemplazo");
    return ejecutar(s.file(new MockMultipartFile("archivo", nombre, "application/octet-stream", contenido)), quien);
  }
}
