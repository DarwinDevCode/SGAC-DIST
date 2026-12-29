package ec.edu.uteq.sgac.acceso;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-07, CU-08 y CU-09 (RF-005 a RF-008). */
class CatalogosTest extends PruebaDeAcceso {

  @Test
  @DisplayName("Un período exige fechas en orden y nombre único")
  void periodos() {
    String nombre = "Período " + numero();
    var vacio = enviar("/api/v1/periodos", admin, Map.of("nombre", ""));
    assertThat(List.of(vacio.error("nombre"), vacio.error("fechaInicio"), vacio.error("fechaFin"))).noneMatch(String::isEmpty);
    assertThat(enviar("/api/v1/periodos", admin, Map.of("nombre", nombre, "fechaInicio", "2027-05-10", "fechaFin", "2027-05-01")).error("fechaFin")).isNotEmpty();
    assertThat(enviar("/api/v1/periodos", admin, Map.of("nombre", nombre, "fechaInicio", "ayer", "fechaFin", "2027-05-01")).estado()).isEqualTo(400);
    int anio = anio();
    int id = periodo(nombre, anio + "-05-01", anio + "-09-30").cuerpo().get("id").asInt();
    assertThat(periodo(nombre.toUpperCase(), anio + "-11-01", anio + "-12-30").error("nombre")).isNotEmpty();
    assertThat(cambiar("/api/v1/periodos/" + id, admin, Map.of("nombre", nombre, "fechaInicio", anio + "-05-03", "fechaFin", anio + "-09-30")).texto("fechaInicio")).isEqualTo(anio + "-05-03");
    assertThat(cambiar("/api/v1/periodos/999999", admin, Map.of("nombre", "x", "fechaInicio", "2027-05-03", "fechaFin", "2027-09-30")).estado()).isEqualTo(404);
  }

  @Test
  @DisplayName("Dos períodos no comparten ningún día, tampoco si se registran a la vez")
  void periodosSinCruce() throws InterruptedException {
    int anio = anio();
    String nombre = "Período " + numero();
    int id = periodo(nombre, anio + "-03-01", anio + "-06-30").cuerpo().get("id").asInt();
    assertThat(periodo("Período " + numero(), anio + "-06-30", anio + "-10-31").error("fechaInicio")).contains(nombre, "01/03/" + anio, "30/06/" + anio);
    assertThat(periodo("Período " + numero(), anio + "-01-10", anio + "-12-31").estado()).as("lo contiene").isEqualTo(400);
    assertThat(periodo("Período " + numero(), anio + "-04-01", anio + "-05-01").estado()).as("queda dentro").isEqualTo(400);
    int siguiente = periodo("Período " + numero(), anio + "-07-01", anio + "-10-31").cuerpo().get("id").asInt();
    assertThat(cambiar("/api/v1/periodos/" + siguiente, admin, Map.of("nombre", "Período " + numero(), "fechaInicio", anio + "-06-15", "fechaFin", anio + "-10-31")).error("fechaInicio")).contains(nombre);
    assertThat(cambiar("/api/v1/periodos/" + id, admin, Map.of("nombre", nombre, "fechaInicio", anio + "-03-05", "fechaFin", anio + "-06-30")).estado()).as("no choca consigo mismo").isEqualTo(200);

    int otro = anio();
    var estados = new ConcurrentLinkedQueue<Integer>();
    var hilos = List.of(1, 2, 3, 4).stream().map(i -> Thread.ofVirtual().start(() -> estados.add(periodo("Período " + numero(), otro + "-03-0" + i, otro + "-06-30").estado()))).toList();
    for (Thread h : hilos) h.join();
    assertThat(estados).hasSize(4).containsOnlyOnce(201).allMatch(e -> e == 201 || e == 400 || e == 409);
  }

  @Test
  @DisplayName("Solo un período queda vigente, también con marcas simultáneas")
  void vigente() throws InterruptedException {
    int a = periodo("Período " + numero());
    int b = periodo("Período " + numero());
    cambiar("/api/v1/periodos/" + a + "/vigente", admin, null);
    assertThat(cambiar("/api/v1/periodos/" + b + "/vigente", admin, null).cuerpo().get("vigente").asBoolean()).isTrue();
    assertThat(vigentes()).isEqualTo(1);
    var estados = new ConcurrentLinkedQueue<Integer>();
    var hilos = List.of(a, b, a, b).stream().map(id -> Thread.ofVirtual().start(() -> estados.add(cambiar("/api/v1/periodos/" + id + "/vigente", admin, null).estado()))).toList();
    for (Thread h : hilos) h.join();
    assertThat(estados).hasSize(4).allMatch(e -> e == 200 || e == 409);
    assertThat(vigentes()).isEqualTo(1);
  }

  @Test
  @DisplayName("Una carrera pertenece a una unidad activa y su código no se repite")
  void carreras() {
    int unidad = unidad();
    int id = carrera(unidad);
    String codigo = obtener("/api/v1/carreras", admin).cuerpo().valueStream().filter(c -> c.get("id").asInt() == id).findFirst().orElseThrow().get("codigo").asString();
    assertThat(enviar("/api/v1/carreras", admin, Map.of("codigo", "X", "nombre", "X")).error("idUnidad")).isNotEmpty();
    assertThat(enviar("/api/v1/carreras", admin, Map.of("idUnidad", unidad, "codigo", codigo.toLowerCase(), "nombre", "Otra")).error("codigo")).contains(codigo);
    assertThat(cambiar("/api/v1/unidades/" + unidad + "/estado", admin, Map.of("activo", false)).estado()).isEqualTo(204);
    assertThat(enviar("/api/v1/carreras", admin, Map.of("idUnidad", unidad, "codigo", "N" + numero(), "nombre", "Nueva")).error("idUnidad")).isNotEmpty();
    assertThat(cambiar("/api/v1/carreras/" + id, admin, Map.of("idUnidad", unidad, "codigo", codigo, "nombre", "Corregida")).texto("nombre")).as("se corrige aunque su unidad esté desactivada").isEqualTo("Corregida");
  }

  @Test
  @DisplayName("El código de una asignatura no se repite en su carrera, pero sí en otra")
  void asignaturas() {
    int unidad = unidad();
    int a = carrera(unidad);
    int b = carrera(unidad);
    assertThat(asignatura(a, "PRG-1").estado()).isEqualTo(201);
    assertThat(asignatura(a, "prg-1").error("codigo")).contains("PRG-1");
    assertThat(asignatura(b, "PRG-1").estado()).isEqualTo(201);
    assertThat(enviar("/api/v1/asignaturas", admin, Map.of("idCarrera", a, "codigo", "Z", "nombre", "Z", "nivel", 13)).error("nivel")).isNotEmpty();
    assertThat(cambiar("/api/v1/carreras/" + b + "/estado", admin, Map.of("activo", false)).estado()).isEqualTo(204);
    assertThat(asignatura(b, "PRG-2").error("idCarrera")).isNotEmpty();
  }

  @Test
  @DisplayName("Cambio de carrera: se permite sin ofertas y se rechaza con ofertas o si Concurso no responde")
  void cambioDeCarrera() {
    int unidad = unidad();
    int a = carrera(unidad);
    int b = carrera(unidad);
    int id = asignatura(a, "CAM-1").cuerpo().get("id").asInt();
    String noComprobado = "No se pudo comprobar si la asignatura tiene ofertas. Inténtalo más tarde.";

    int antes = CONCURSO.recibidas();
    assertThat(mover(id, a, "Otro nombre").texto("nombre")).isEqualTo("Otro nombre");
    assertThat(CONCURSO.recibidas()).as("editar otros datos no consulta a Concurso").isEqualTo(antes);

    CONCURSO.responder(200, "{\"tieneOfertas\":true}", 0);
    var conOfertas = mover(id, b, "Otro nombre");
    assertThat(conOfertas.estado()).isEqualTo(409);
    assertThat(conOfertas.texto("detail")).isEqualTo("RF-007: la asignatura ya fue ofertada; desactívala y registra una nueva en la otra carrera");
    assertThat(CONCURSO.ultimaAutorizacion()).isEqualTo("Bearer " + admin);

    CONCURSO.responder(200, "{\"tieneOfertas\":false}", 0);
    assertThat(mover(id, b, "Otro nombre").cuerpo().get("idCarrera").asInt()).isEqualTo(b);

    CONCURSO.responder(200, "{\"tieneOfertas\":false}", 2000);
    assertThat(mover(id, a, "Otro nombre").texto("detail")).as("respuesta tardía").isEqualTo(noComprobado);
    CONCURSO.responder(200, "{}", 0);
    assertThat(mover(id, a, "Otro nombre").texto("detail")).as("respuesta incompleta").isEqualTo(noComprobado);
    CONCURSO.responder(500, "{}", 0);
    for (int i = 0; i < 10; i++) assertThat(mover(id, a, "Otro nombre").estado()).as("error de Concurso").isEqualTo(503);

    CONCURSO.responder(200, "{\"tieneOfertas\":false}", 0);
    int hechas = CONCURSO.recibidas();
    assertThat(mover(id, a, "Otro nombre").texto("detail")).as("circuito abierto").isEqualTo(noComprobado);
    assertThat(CONCURSO.recibidas()).isEqualTo(hechas);
    assertThat(mover(id, b, "Se edita").texto("nombre")).as("lo demás sigue funcionando").isEqualTo("Se edita");
  }

  @Test
  @DisplayName("Una asignatura tiene un responsable por período y solo puede ser un docente activo")
  void responsables() {
    int unidad = unidad();
    int asignatura = asignatura(carrera(unidad), "RES-1").cuerpo().get("id").asInt();
    int periodo = periodo("Período " + numero());
    int uno = idDe(estudiante());
    int dos = idDe(estudiante());
    assertThat(asignar(asignatura, periodo, uno).error("idDocente")).isNotEmpty();
    for (int d : List.of(uno, dos)) enviar("/api/v1/cuentas/" + d + "/roles", admin, Map.of("rol", "DOCENTE", "idUnidad", unidad));
    assertThat(asignar(asignatura, periodo, uno).estado()).isEqualTo(200);
    assertThat(asignar(asignatura, periodo, dos).cuerpo().get("idDocente").asInt()).isEqualTo(dos);
    assertThat(obtener("/api/v1/responsables?periodo=" + periodo, admin).cuerpo()).hasSize(1);
    cambiar("/api/v1/cuentas/" + uno + "/estado", admin, Map.of("activa", false));
    assertThat(asignar(asignatura, periodo, uno).error("idDocente")).isNotEmpty();
  }

  private Respuesta asignar(int asignatura, int periodo, int docente) {
    return cambiar("/api/v1/responsables", admin, Map.of("idAsignatura", asignatura, "idPeriodo", periodo, "idDocente", docente));
  }

  private Respuesta asignatura(int carrera, String codigo) {
    return enviar("/api/v1/asignaturas", admin, Map.of("idCarrera", carrera, "codigo", codigo, "nombre", "Asignatura " + codigo, "nivel", 3));
  }

  private Respuesta mover(int id, int carrera, String nombre) {
    return cambiar("/api/v1/asignaturas/" + id, admin, Map.of("idCarrera", carrera, "codigo", "CAM-1", "nombre", nombre, "nivel", 3));
  }

  private int periodo(String nombre) {
    int anio = anio();
    return periodo(nombre, anio + "-05-01", anio + "-09-30").cuerpo().get("id").asInt();
  }

  private Respuesta periodo(String nombre, String inicio, String fin) {
    return enviar("/api/v1/periodos", admin, Map.of("nombre", nombre, "fechaInicio", inicio, "fechaFin", fin));
  }

  /** Un año distinto cada vez, para que los períodos de una prueba no se crucen con los de otra. */
  private static int anio() {
    return 2100 + numero();
  }

  private static int vigentes() {
    return PROPIETARIO.sql("SELECT count(*) FROM academico.periodo_academico WHERE vigente").query(Integer.class).single();
  }
}
