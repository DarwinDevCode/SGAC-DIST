package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** CU-13: preparar y publicar una convocatoria (RF-008 a RF-010, RF-057). */
class ConvocatoriasTest extends PruebaDeConcurso {
  private static final String RUTA = "/api/v1/convocatorias";
  private int carrera;
  private int periodo;
  private int asignatura;
  private String token;

  @BeforeEach
  void carreraNueva() {
    carrera = carrera();
    periodo = periodo();
    asignatura = asignatura(carrera);
    responsable(asignatura, periodo, docente());
    token = coordinador(carrera);
  }

  @Test
  @DisplayName("Un borrador puede guardarse incompleto y toma la versión vigente del reglamento")
  void borrador() {
    var r = enviar(RUTA, token, Map.of("tipo", "EXTRAORDINARIA", "idPeriodo", periodo, "revision", 0));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    assertThat(r.cuerpo().get("etapa").asString()).isEqualTo("BORRADOR");
    assertThat(r.cuerpo().get("nombre").asString()).isEqualTo("Convocatoria extraordinaria Período " + periodo);
    assertThat(r.cuerpo().get("version").get("id").asInt()).isEqualTo(1);
    assertThat(r.cuerpo().get("version").get("requisitos").size()).isPositive();
    assertThat(r.cuerpo().get("version").get("documentos").size()).isPositive();
    assertThat(enviar(RUTA, token, Map.of("tipo", "EXTRAORDINARIA", "idPeriodo", periodo, "revision", 0)).cuerpo().get("nombre").asString()).endsWith(" n.º 2");
    var vacia = enviar(RUTA, token, Map.of("revision", 0));
    assertThat(vacia.error("tipo")).isNotEmpty();
    assertThat(vacia.error("idPeriodo")).isNotEmpty();
  }

  @Test
  @DisplayName("No se publica una convocatoria incompleta, y se informa a la vez todo lo que falta")
  void incompleta() {
    var vacia = enviar(RUTA + "/comprobacion?conBases=false", token, Map.of("revision", 0));
    assertThat(vacia.cuerpo().get("errores").propertyNames())
        .containsExactlyInAnyOrder("tipo", "idPeriodo", "ofertas", "inscripcionDesde", "inscripcionHasta", "oposicionPrevista", "bases");
    var enBlanco = enviar(RUTA + "/comprobacion?conBases=true", token, Map.of("revision", 0, "ofertas", List.of(Map.of()), "calendario", List.of(Map.of())));
    assertThat(enBlanco.cuerpo().get("errores").propertyNames()).contains("ofertas[0].idAsignatura", "ofertas[0].idModalidad", "ofertas[0].cupos", "calendario[0].nombre", "calendario[0].fecha");
    assertThat(enviar(RUTA, token, "{\"revision\":0,\"ofertas\":[null]}").estado()).isEqualTo(400);
    assertThat(enviar(RUTA + "/comprobacion?conBases=true", token, edicion(periodo, asignatura)).estado()).isEqualTo(204);

    int id = enviar(RUTA, token, Map.of("tipo", "ORDINARIA", "idPeriodo", periodo, "revision", 0)).cuerpo().get("id").asInt();
    var r = enviar(RUTA + "/" + id + "/publicacion", token, Map.of("tipo", "ORDINARIA", "idPeriodo", periodo, "revision", 0));
    assertThat(r.estado()).isEqualTo(400);
    for (String campo : List.of("ofertas", "inscripcionDesde", "inscripcionHasta", "oposicionPrevista", "bases")) assertThat(r.error(campo)).as(campo).isNotEmpty();

    int sinDocente = asignatura(carrera);
    r = enviar(RUTA + "/" + id + "/publicacion", token, edicion(periodo, asignatura, sinDocente));
    assertThat(r.error("ofertas[1].idAsignatura")).startsWith("No tiene docente responsable");
    assertThat(r.error("ofertas[0].idAsignatura")).isEmpty();
    assertThat(obtener(RUTA + "/" + id, token).cuerpo().get("ofertas")).as("no se guarda nada si falta algo").isEmpty();
  }

  @Test
  @DisplayName("RN-01: la inscripción no empieza antes de publicar y dura los días laborables del reglamento")
  void plazoDeInscripcion() {
    LocalDate lunes = HOY.plusMonths(2).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
    LocalDate viernes = lunes.plusDays(4);
    LocalDate siguiente = lunes.plusDays(7);
    String fin = "inscripcionHasta";
    assertThat(comprobar(HOY.minusDays(1), cierre(HOY.minusDays(1))).error("inscripcionDesde")).isEqualTo("La inscripción no puede empezar antes de publicar la convocatoria.");
    assertThat(comprobar(HOY, cierre(HOY)).estado()).as("puede empezar el día en que se publica").isEqualTo(204);

    String esperado = "La inscripción debe durar 5 días laborables: con este inicio termina el %s.";
    assertThat(comprobar(lunes, viernes).estado()).isEqualTo(204);
    assertThat(comprobar(lunes, viernes.minusDays(1)).error(fin)).as("plazo corto").isEqualTo(esperado.formatted(fecha(viernes)));
    assertThat(comprobar(lunes, siguiente).error(fin)).as("plazo largo").isEqualTo(esperado.formatted(fecha(viernes)));

    int feriado = PROPIETARIO.sql("INSERT INTO normativa.dia_no_laborable (fecha_inicio, fecha_fin, tipo, descripcion) VALUES (:dia, :dia, 'FERIADO', 'Feriado de prueba') RETURNING id_dia")
        .param("dia", lunes.plusDays(2)).query(Integer.class).single();
    try {
      assertThat(comprobar(lunes, viernes).error(fin)).as("el feriado no cuenta").isEqualTo(esperado.formatted(fecha(siguiente)));
      assertThat(comprobar(lunes, siguiente).estado()).as("con un feriado termina un día laborable después").isEqualTo(204);
    } finally {
      PROPIETARIO.sql("DELETE FROM normativa.dia_no_laborable WHERE id_dia = :id").param("id", feriado).update();
    }

    var b = borradorCompleto(token, periodo, asignatura);
    String ruta = RUTA + "/" + b.get("id").asInt();
    var corta = con(con(edicion(periodo, asignatura), fin, HOY.toString()), "revision", b.get("revision").asInt());
    assertThat(enviar(ruta + "/publicacion", token, corta).error(fin)).startsWith("La inscripción debe durar 5 días laborables");
    assertThat(obtener(ruta, token).cuerpo().get("etapa").asString()).isEqualTo("BORRADOR");
    assertThat(cambiar(ruta, token, corta).estado()).as("en el borrador se puede guardar").isEqualTo(200);
  }

  private Respuesta comprobar(LocalDate desde, LocalDate hasta) {
    var d = con(con(con(edicion(periodo, asignatura), "inscripcionDesde", desde.toString()), "inscripcionHasta", hasta.toString()), "oposicionPrevista", hasta.plusDays(10).toString());
    return enviar(RUTA + "/comprobacion?conBases=true", token, d);
  }

  private static String fecha(LocalDate d) {
    return d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
  }

  @Test
  @DisplayName("Rechaza fechas en desorden, cupos y horas fuera de los límites de la modalidad, y asignaturas repetidas o ajenas")
  void datosInvalidos() {
    var d = edicion(periodo, asignatura, asignatura, asignatura(carrera()));
    d.putAll(Map.of("inscripcionDesde", HOY.plusDays(5).toString(), "inscripcionHasta", HOY.toString(), "oposicionPrevista", HOY.toString()));
    List<Map<String, Object>> ofertas = ofertas(d);
    ofertas.get(0).putAll(Map.of("cupos", 0, "horasSemanales", 500));
    d.put("calendario", List.of(Map.of("nombre", " "), Map.of("nombre", "Charla", "fecha", HOY.toString()), Map.of("nombre", "Charla", "fecha", HOY.toString())));
    var r = enviar(RUTA, token, d);
    assertThat(r.estado()).isEqualTo(400);
    assertThat(r.cuerpo().get("errores").propertyNames()).containsExactlyInAnyOrder("inscripcionHasta", "oposicionPrevista", "ofertas[0].cupos", "ofertas[0].horasSemanales",
        "ofertas[1].idAsignatura", "ofertas[2].idAsignatura", "calendario[0].nombre", "calendario[0].fecha", "calendario[2].nombre");
    var limites = PROPIETARIO.sql("SELECT horas_min || ',' || horas_max FROM normativa.modalidad WHERE id_modalidad = :id").param("id", modalidad("Docencia")).query(String.class).single().split(",");
    assertThat(r.error("ofertas[0].horasSemanales")).as("los límites salen del reglamento").contains(String.valueOf((int) Double.parseDouble(limites[0])), String.valueOf((int) Double.parseDouble(limites[1])));
  }

  @Test
  @DisplayName("Publica la convocatoria completa, ligada a la versión, y ya no se puede cambiar ni descartar")
  void publicar() {
    var c = publicada(token, periodo, asignatura);
    String ruta = RUTA + "/" + c.get("id").asInt();
    assertThat(c.get("etapa").asString()).isEqualTo("INSCRIPCION_ABIERTA");
    assertThat(c.get("publicadaEn").isNull()).isFalse();
    assertThat(c.get("ofertas").get(0).get("docente").asString()).startsWith("Ing. Nombre");
    assertThat(c.get("bases").get("nombre").asString()).isEqualTo("bases.pdf");
    var otra = con(edicion(periodo, asignatura), "revision", c.get("revision").asInt());
    assertThat(cambiar(ruta, token, otra).estado()).isEqualTo(409);
    assertThat(enviar(ruta + "/publicacion", token, otra).estado()).isEqualTo(409);
    assertThat(subirBases(c.get("id").asInt(), token, "otras.pdf", PDF).estado()).isEqualTo(409);
    assertThat(pedir(HttpMethod.DELETE, ruta, token, null).estado()).isEqualTo(409);
    assertThat(PROPIETARIO.sql("SELECT count(*) FROM soporte.auditoria WHERE tabla = 'seleccion.convocatoria' AND id_registro = :id::text AND id_usuario IS NOT NULL")
        .param("id", c.get("id").asInt()).query(Integer.class).single()).as("queda en la auditoría").isGreaterThanOrEqualTo(2);
  }

  @Test
  @DisplayName("Un borrador se puede cambiar de período, de asignaturas y de calendario")
  void editar() {
    var b = borradorCompleto(token, periodo, asignatura);
    int otroPeriodo = periodo();
    int otra = asignatura(carrera);
    var d = con(con(edicion(otroPeriodo, otra), "revision", b.get("revision").asInt()), "calendario", List.of(Map.of("nombre", "Resultados", "fecha", HOY.plusDays(30).toString())));
    var r = cambiar(RUTA + "/" + b.get("id").asInt(), token, d);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("idPeriodo").asInt()).isEqualTo(otroPeriodo);
    assertThat(r.cuerpo().get("nombre").asString()).endsWith("Período " + otroPeriodo);
    assertThat(r.cuerpo().get("ofertas").size()).isOne();
    assertThat(r.cuerpo().get("ofertas").get(0).get("idAsignatura").asInt()).isEqualTo(otra);
    assertThat(r.cuerpo().get("calendario").get(0).get("nombre").asString()).isEqualTo("Resultados");
    assertThat(r.cuerpo().get("bases").isNull()).as("las bases se conservan").isFalse();
    assertThat(cambiar(RUTA + "/" + b.get("id").asInt(), token, d).estado()).as("la revisión anterior ya no sirve").isEqualTo(409);
  }

  @Test
  @DisplayName("Dos personas que publican el mismo borrador a la vez: solo una lo consigue")
  void simultaneas() {
    var b = borradorCompleto(token, periodo, asignatura);
    var d = con(edicion(periodo, asignatura), "revision", b.get("revision").asInt());
    var estados = IntStream.range(0, 4).mapToObj(i -> CompletableFuture.supplyAsync(() -> enviar(RUTA + "/" + b.get("id").asInt() + "/publicacion", token, d).estado()))
        .toList().stream().map(CompletableFuture::join).toList();
    assertThat(estados).containsOnlyOnce(200);
    assertThat(estados.stream().filter(e -> e == 409)).hasSize(3);
  }

  @Test
  @DisplayName("Un coordinador no ve ni cambia las convocatorias de otra carrera, y otros roles no las administran")
  void permisos() {
    var c = publicada(token, periodo, asignatura);
    String ruta = RUTA + "/" + c.get("id").asInt();
    String ajeno = coordinador(carrera());
    assertThat(obtener(RUTA, ajeno).cuerpo()).isEmpty();
    for (String r : List.of(ruta, ruta + "/bases")) assertThat(obtener(r, ajeno).estado()).as(r).isEqualTo(404);
    assertThat(cambiar(ruta, ajeno, edicion(periodo)).estado()).isEqualTo(404);
    assertThat(pedir(HttpMethod.DELETE, ruta, ajeno, null).estado()).isEqualTo(404);
    for (String rol : List.of("DOCENTE", "ESTUDIANTE", "ADMINISTRADOR", "DECANO", "GESTOR_NORMATIVO")) {
      String otro = LlavesDePrueba.token(persona(rol, null), rol);
      assertThat(enviar(RUTA, otro, edicion(periodo)).estado()).as(rol).isEqualTo(403);
      assertThat(obtener(RUTA + "/opciones", otro).estado()).as(rol).isEqualTo(403);
    }
    assertThat(obtener(RUTA, null).estado()).isEqualTo(401);
  }

  @Test
  @DisplayName("CU-15: un estudiante ve las convocatorias publicadas de todas las carreras y sus bases, y nunca un borrador")
  void consultaDelEstudiante() {
    var publicada = publicada(token, periodo, asignatura);
    int otraCarrera = carrera();
    int otra = asignatura(otraCarrera);
    responsable(otra, periodo, docente());
    var deOtraCarrera = publicada(coordinador(otraCarrera), periodo, otra);
    var borrador = borradorCompleto(token, periodo, asignatura);

    String estudiante = LlavesDePrueba.token(persona("ESTUDIANTE", null), "ESTUDIANTE");
    List<Integer> vistas = new ArrayList<>();
    obtener(RUTA, estudiante).cuerpo().forEach(c -> vistas.add(c.get("id").asInt()));
    assertThat(vistas).contains(publicada.get("id").asInt(), deOtraCarrera.get("id").asInt()).doesNotContain(borrador.get("id").asInt());
    String ruta = RUTA + "/" + publicada.get("id").asInt();
    var detalle = obtener(ruta, estudiante).cuerpo();
    assertThat(detalle.get("version").get("requisitos").size()).isPositive();
    assertThat(detalle.get("ofertas").get(0).get("cupos").asInt()).isOne();
    assertThat(obtener(ruta + "/bases", estudiante).original().getContentAsByteArray()).isEqualTo(PDF);

    String oculta = RUTA + "/" + borrador.get("id").asInt();
    for (String r : List.of(oculta, oculta + "/bases")) assertThat(obtener(r, estudiante).estado()).as(r).isEqualTo(404);
    assertThat(cambiar(ruta, estudiante, edicion(periodo)).estado()).isEqualTo(403);
    assertThat(subirBases(borrador.get("id").asInt(), estudiante, "bases.pdf", PDF).estado()).isEqualTo(403);
    assertThat(obtener(RUTA, LlavesDePrueba.token(persona("DOCENTE", null), "DOCENTE")).estado()).isEqualTo(403);
  }

  @Test
  @DisplayName("Las bases se admiten por su contenido, hasta 5 MB, y se descargan tal como se subieron")
  void bases() {
    int id = enviar(RUTA, token, edicion(periodo, asignatura)).cuerpo().get("id").asInt();
    assertThat(subirBases(id, token, "bases.pdf", "<html>no es un PDF</html>".getBytes(StandardCharsets.UTF_8)).error("bases")).contains("PDF");
    byte[] grande = new byte[5 * 1024 * 1024 + 1];
    System.arraycopy(PDF, 0, grande, 0, PDF.length);
    assertThat(subirBases(id, token, "bases.pdf", grande).error("bases")).contains("5 MB");
    assertThat(subirBases(id, token, "bases.pdf", new byte[0]).estado()).isEqualTo(400);
    long antes = archivosGuardados();
    assertThat(subirBases(id, token, "..\\..\\Bases año 2026.pdf", PDF).cuerpo().get("bases").get("nombre").asString()).isEqualTo("Bases año 2026.pdf");
    assertThat(subirBases(id, token, "bases 2.pdf", PDF).estado()).isEqualTo(200);
    assertThat(archivosGuardados()).as("al reemplazarlas, las anteriores se eliminan").isEqualTo(antes + 1);
    var descarga = obtener(RUTA + "/" + id + "/bases", token).original();
    assertThat(descarga.getContentAsByteArray()).isEqualTo(PDF);
    assertThat(descarga.getHeader("Content-Disposition")).startsWith("attachment").contains("bases%202.pdf");
    assertThat(pedir(HttpMethod.DELETE, RUTA + "/" + id, token, null).estado()).isEqualTo(204);
    assertThat(archivosGuardados()).as("al descartar el borrador, sus bases también").isEqualTo(antes);
    assertThat(obtener(RUTA + "/" + id, token).estado()).isEqualTo(404);
  }

  @Test
  @DisplayName("El cierre propuesto cuenta los días laborables del reglamento y omite los días no laborables")
  void cierrePropuesto() {
    LocalDate lunes = LocalDate.of(2031, 3, 3);
    PROPIETARIO.sql("INSERT INTO normativa.dia_no_laborable (fecha_inicio, fecha_fin, tipo, descripcion) VALUES ('2031-03-04', '2031-03-05', 'FERIADO', 'Feriado de prueba')").update();
    var r = obtener(RUTA + "/cierre-propuesto?desde=" + lunes, token).cuerpo();
    assertThat(r.get("hasta").asString()).as("5 días laborables sin contar el 4 y el 5").isEqualTo("2031-03-11").isEqualTo(cierre(lunes).toString());
    assertThat(r.get("noLaborables").get(0).get("descripcion").asString()).isEqualTo("Feriado de prueba");
  }

  @Test
  @DisplayName("Las opciones traen solo la carrera del coordinador, con el docente responsable de cada período")
  void opciones() {
    int sinDocente = asignatura(carrera);
    var o = obtener(RUTA + "/opciones", token).cuerpo();
    Map<Integer, Integer> responsables = new HashMap<>();
    o.get("asignaturas").forEach(a -> responsables.put(a.get("id").asInt(), a.get("responsables").size()));
    assertThat(responsables).isEqualTo(Map.of(asignatura, 1, sinDocente, 0));
    assertThat(o.get("version").get("diasInscripcion").asInt()).isPositive();
    List<Integer> periodos = new ArrayList<>();
    o.get("periodos").forEach(p -> periodos.add(p.get("id").asInt()));
    assertThat(periodos).contains(periodo);
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> ofertas(Map<String, Object> d) {
    return (List<Map<String, Object>>) d.get("ofertas");
  }

  private static long archivosGuardados() {
    Path raiz = Path.of("target", "archivos-de-prueba", "bases");
    if (!Files.exists(raiz)) return 0;
    try (var s = Files.list(raiz)) {
      return s.count();
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }
}
