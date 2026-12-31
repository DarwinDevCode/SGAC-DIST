package ec.edu.uteq.sgac.ayudantias;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** CU-32 y CU-40 a CU-44: incumplimientos, terminación, reemplazo, informe final y certificado (RF-034 a RF-039). */
class CierreTest extends PruebaDeAyudantias {
  private static final Archivo RENUNCIA = new Archivo("renuncia.pdf", "%PDF-1.4 renuncia".getBytes(StandardCharsets.US_ASCII));
  private static final Map<String, Object> RESOLUCION = Map.of("organo", "Consejo Directivo", "numero", "CD-" + numero(), "fecha", HOY.toString());
  @Autowired private RabbitTemplate rabbit;
  private int unidad;
  private int carrera;
  private int version;
  private int oferta;
  private int perdida;
  private int renuncia;
  private int docente;
  private int estudiante;
  private int id;
  private String ayudante;
  private String responsable;
  private String coordinador;
  private String decano;

  @BeforeEach
  void designada() {
    preparar(HOY.minusDays(60), HOY.plusDays(60));
  }

  private void preparar(LocalDate desde, LocalDate hasta) {
    unidad = numero();
    carrera = carrera(unidad);
    version = version();
    perdida = numero();
    renuncia = numero();
    sql("INSERT INTO normativa.causal_terminacion VALUES (%1$d, %3$d, 'PERDIDA', 'Incumplimiento reiterado', 1), (%2$d, %3$d, 'FINALIZACION', 'Renuncia', 1)", perdida, renuncia, version);
    oferta = oferta(convocatoria(carrera, periodo(desde, hasta), version), asignatura(carrera), version, 1);
    docente = docente(unidad);
    estudiante = estudiante();
    id = ayudantia(postulacion(oferta, estudiante, "GANADORA", 1), version, docente, desde);
    ayudante = LlavesDePrueba.token(estudiante, "ESTUDIANTE");
    responsable = LlavesDePrueba.token(docente, "DOCENTE");
    coordinador = coordinador(carrera);
    decano = LlavesDePrueba.token(persona(), "DECANO", c -> c.claim("unidad", unidad));
  }

  @Test
  @DisplayName("RF-034: el docente registra incumplimientos, se avisa al coordinador y al Decano, y al superar el umbral queda señalada la causal")
  void incumplimientos() {
    int jefe = conRol("COORDINADOR", carrera, null);
    int autoridad = conRol("DECANO", null, unidad);
    for (int i = 1; i <= 2; i++) assertThat(incumplio(HOY.minusDays(i), "No asistió a la tutoría " + i).cuerpo().get("causalDePerdida").asBoolean()).isFalse();
    var r = incumplio(HOY, "No entregó la guía");
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    assertThat(r.cuerpo().get("causalDePerdida").asBoolean()).isTrue();
    assertThat(r.cuerpo().get("incumplimientos").get(0).get("descripcion").asString()).isEqualTo("No entregó la guía");
    String evento = ultimoEvento("incumplimiento.registrado");
    Contratos.comprobarEvento("eventos/incumplimiento.registrado.v1.json", evento);
    var datos = json.readTree(evento).get("datos");
    assertThat(datos.get("total").asInt()).isEqualTo(3);
    assertThat(datos.get("coordinadores").get(0).asInt()).isEqualTo(jefe);
    assertThat(datos.get("decanos").get(0).asInt()).isEqualTo(autoridad);

    r = incumplio(HOY.plusDays(1), " ");
    assertThat(r.cuerpo().get("errores").propertyNames()).containsExactlyInAnyOrder("fecha", "descripcion");
    assertThat(enviar(ruta() + "/incumplimientos", coordinador, Map.of("fecha", HOY.toString(), "descripcion", "x")).estado()).isEqualTo(403);
    assertThat(enviar(ruta() + "/incumplimientos", LlavesDePrueba.token(docente(unidad), "DOCENTE"), Map.of("fecha", HOY.toString(), "descripcion", "x")).estado()).as("de otro docente").isEqualTo(404);
  }

  @Test
  @DisplayName("RF-035: la pérdida exige causal del reglamento y resolución; la ayudantía queda terminada y el evento lleva lo que inhabilita")
  void perdida() {
    var r = terminar(perdida, HOY, null, null);
    assertThat(r.estado()).isEqualTo(400);
    assertThat(r.cuerpo().get("errores").propertyNames()).containsExactlyInAnyOrder("resolucion.organo", "resolucion.numero", "resolucion.fecha");
    int ajena = numero();
    sql("INSERT INTO normativa.causal_terminacion VALUES (%d, %d, 'PERDIDA', 'De otro reglamento', 1)", ajena, version());
    assertThat(terminar(ajena, HOY, RESOLUCION, null).error("idCausal")).isNotEmpty();
    assertThat(terminar(perdida, HOY.plusDays(1), RESOLUCION, null).error("fecha")).isNotEmpty();
    aprobada(HOY.minusDays(3), "08:00", "10:00");
    assertThat(terminar(perdida, HOY.minusDays(4), RESOLUCION, null).error("fecha")).startsWith("Hay actividades validadas hasta el ");

    r = terminar(perdida, HOY, RESOLUCION, null);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    assertThat(r.cuerpo().get("terminacion").get("resolucion").asString()).startsWith("Consejo Directivo, CD-");
    assertThat(r.cuerpo().get("acciones").get("reemplazo").asBoolean()).isTrue();
    assertThat(r.cuerpo().get("faltante").asString()).contains("terminó por pérdida");
    String evento = ultimoEvento("ayudantia.terminada");
    Contratos.comprobarEvento("eventos/ayudantia.terminada.v1.json", evento);
    assertThat(json.readTree(evento).get("datos").get("estado").asString()).isEqualTo("TERMINADA_PERDIDA");
    assertThat(terminar(perdida, HOY, RESOLUCION, null).detalle()).isEqualTo("La ayudantía ya terminó.");
    assertThat(incumplio(HOY, "Tarde").estado()).isEqualTo(409);
    assertThat(informe(true, null).estado()).isEqualTo(409);
  }

  @Test
  @DisplayName("RF-063: la finalización admite el archivo de respaldo en lugar de la resolución, y se puede descargar")
  void finalizacion() throws Exception {
    assertThat(terminar(renuncia, HOY, null, null).error("archivo")).isEqualTo("Adjunta el respaldo o indica la resolución.");
    int tardia = actividad(HOY, "08:00", "10:00");
    var r = terminar(renuncia, HOY.minusDays(1), null, RENUNCIA);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    assertThat(r.cuerpo().get("terminacion").get("respaldo").asString()).isEqualTo("renuncia.pdf");
    assertThat(descargar(ruta() + "/terminacion/respaldo", decano)).isEqualTo(RENUNCIA.contenido());
    assertThat(obtener(ruta() + "/terminacion/respaldo", coordinador(carrera(unidad))).estado()).as("de otra carrera").isEqualTo(404);
    assertThat(revisar(tardia).detalle()).startsWith("La ayudantía terminó el ");
  }

  @Test
  @DisplayName("RN-17: el cupo libre es del siguiente en la calificación final; solo él se designa, desde el día siguiente y una sola vez")
  void reemplazo() {
    int segundo = postulacion(oferta, estudiante(), "NO_GANADORA", 2);
    int tercero = postulacion(oferta, estudiante(), "NO_GANADORA", 3);
    postulacion(oferta, estudiante(), "NO_GANADORA", 20);
    assertThat(obtener(ruta() + "/reemplazos", coordinador).estado()).as("sigue activa").isEqualTo(409);
    terminar(renuncia, HOY, null, RENUNCIA);
    var orden = obtener(ruta() + "/reemplazos", coordinador).cuerpo();
    assertThat(orden.get("impedimento").isNull()).isTrue();
    assertThat(situaciones(orden)).as("quien no alcanzó el mínimo no aparece").containsExactly(segundo + " SIGUIENTE", tercero + " EN_ESPERA");
    var p = obtener(ruta() + "/reemplazos/" + segundo, coordinador).cuerpo();
    assertThat(p.get("periodoDesde").asString()).isEqualTo(HOY.plusDays(1).toString());
    assertThat(p.get("impedimento").isNull()).as(p.toString()).isTrue();

    assertThat(obtener(ruta() + "/reemplazos/" + tercero, coordinador).detalle()).contains("le toca a otro estudiante");
    assertThat(enviar(RUTA, coordinador, designacion(tercero, HOY.plusDays(1), id)).estado()).as("no se salta el orden").isEqualTo(404);
    assertThatThrownBy(() -> sql("INSERT INTO ayudantia.ayudantia (id_postulacion, id_modalidad, horas_semanales, fecha_inicio, id_reemplaza_a, id_designada_por) VALUES (%d, %d, 6, '%s', %d, %d)", tercero, version,
        HOY.plusDays(1), id, docente)).as("tampoco en la base").hasMessageContaining("RN-17: el reemplazo sigue el orden");
    assertThat(enviar(RUTA, coordinador, designacion(segundo, HOY, id)).error("fechaInicio")).isNotEmpty();
    assertThat(enviar(RUTA, coordinador, designacion(segundo, HOY.plusDays(1), null)).estado()).as("sin indicar a quién reemplaza no es ganador").isEqualTo(404);
    var intentos = IntStream.range(0, 3).mapToObj(i -> CompletableFuture.supplyAsync(() -> enviar(RUTA, coordinador, designacion(segundo, HOY.plusDays(1), id)).estado())).toList();
    assertThat(intentos.stream().map(CompletableFuture::join).filter(e -> e == 201)).as("solo uno ocupa el cupo").hasSize(1);
    var cierre = obtener(ruta() + "/cierre", coordinador).cuerpo();
    assertThat(cierre.get("reemplazadaPor").get("id").asInt()).isPositive();
    assertThat(cierre.get("acciones").get("reemplazo").asBoolean()).isFalse();
    orden = obtener(ruta() + "/reemplazos", coordinador).cuerpo();
    assertThat(orden.get("impedimento").asString()).isEqualTo("El cupo ya se ocupó.");
    assertThat(situaciones(orden)).containsExactly(segundo + " DESIGNADO", tercero + " EN_ESPERA");
  }

  @Test
  @DisplayName("RN-17: si a quien le toca no acepta o no puede, se registra el motivo, con documento si existe, y le toca al siguiente")
  void descarte() throws Exception {
    int segundo = postulacion(oferta, estudiante(), "NO_GANADORA", 2);
    int tercero = postulacion(oferta, estudiante(), "NO_GANADORA", 3);
    terminar(renuncia, HOY, null, RENUNCIA);
    assertThat(descartar(tercero, "No contesta", null).estado()).as("todavía no le toca").isEqualTo(409);
    assertThat(descartar(segundo, " ", null).error("motivo")).isEqualTo("Escribe el motivo.");
    long antes = archivosEn("reemplazos");
    var carta = new Archivo("no-acepta.pdf", "%PDF-1.4 no acepto".getBytes(StandardCharsets.US_ASCII));
    var r = descartar(segundo, "Trabaja en ese horario", carta);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    assertThat(situaciones(r.cuerpo())).containsExactly(segundo + " DESCARTADO", tercero + " SIGUIENTE");
    var descarte = r.cuerpo().get("candidatos").get(0).get("descarte");
    assertThat(descarte.get("motivo").asString()).isEqualTo("Trabaja en ese horario");
    assertThat(descarte.get("respaldo").asString()).isEqualTo("no-acepta.pdf");
    String ruta = ruta() + "/reemplazos/" + segundo + "/descarte";
    assertThat(descargar(ruta + "/respaldo", coordinador)).isEqualTo(carta.contenido());
    assertThat(obtener(ruta + "/respaldo", coordinador(carrera(unidad))).estado()).as("de otra carrera").isEqualTo(404);
    assertThat(borrar(ruta, responsable).estado()).as("solo el coordinador").isEqualTo(403);
    assertThat(enviar(RUTA, coordinador, designacion(segundo, HOY.plusDays(1), id)).estado()).isEqualTo(404);

    assertThat(situaciones(borrar(ruta, coordinador).cuerpo())).as("un registro equivocado se corrige").containsExactly(segundo + " SIGUIENTE", tercero + " EN_ESPERA");
    assertThat(archivosEn("reemplazos")).isEqualTo(antes);
    assertThat(borrar(ruta, coordinador).estado()).isEqualTo(404);
    assertThat(descartar(segundo, "No acepta", null).estado()).isEqualTo(201);
    assertThat(enviar(RUTA, coordinador, designacion(tercero, HOY.plusDays(1), id)).estado()).isEqualTo(201);
    assertThat(borrar(ruta, coordinador).detalle()).isEqualTo("El cupo ya se ocupó.");
    assertThat(situaciones(obtener(ruta() + "/reemplazos", coordinador).cuerpo())).as("queda a la vista por qué").containsExactly(segundo + " DESCARTADO", tercero + " DESIGNADO");
    assertThat(PROPIETARIO.sql("SELECT operacion FROM soporte.auditoria WHERE tabla = 'ayudantia.candidato_descartado' AND id_registro = :cual ORDER BY id_auditoria").param("cual", id + "/" + segundo)
        .query(String.class).list()).containsExactly("INSERT", "DELETE", "INSERT");
  }

  @Test
  @DisplayName("RN-13 y RN-17: quien ya tiene el máximo de ayudantías no está disponible y le toca al siguiente; sin candidatos no se designa a nadie")
  void candidatosNoDisponibles() {
    int ocupado = estudiante();
    int segundo = postulacion(oferta, ocupado, "NO_GANADORA", 2);
    int tercero = postulacion(oferta, estudiante(), "NO_GANADORA", 3);
    int periodo = PROPIETARIO.sql("SELECT id_periodo FROM seleccion.convocatoria JOIN seleccion.oferta USING (id_convocatoria) WHERE id_oferta = " + oferta).query(Integer.class).single();
    int otra = oferta(convocatoria(carrera, periodo, version), asignatura(carrera), version, 1);
    ayudantia(postulacion(otra, ocupado, "GANADORA", 1), version, docente, HOY.minusDays(60));
    terminar(renuncia, HOY, null, RENUNCIA);
    var orden = obtener(ruta() + "/reemplazos", coordinador).cuerpo();
    assertThat(situaciones(orden)).containsExactly(segundo + " NO_DISPONIBLE", tercero + " SIGUIENTE");
    assertThat(orden.get("candidatos").get(0).get("impedimento").asString()).isEqualTo("Ya tiene una ayudantía activa en este período.");
    assertThat(situaciones(descartar(tercero, "No contesta", null).cuerpo())).containsExactly(segundo + " NO_DISPONIBLE", tercero + " DESCARTADO");
    assertThat(enviar(RUTA, coordinador, designacion(tercero, HOY.plusDays(1), id)).estado()).isEqualTo(404);
  }

  @Test
  @DisplayName("RF-037 a RF-039: informe final, autorización del Decano y certificado; cada paso exige el anterior y nada cambia después")
  void certificado() throws Exception {
    assertThat(informe(true, null).detalle()).startsWith("Podrás registrarlo cuando termine el período");
    preparar(HOY.minusDays(60), HOY.minusDays(1));
    plantilla(1, "Versión uno");
    aprobada(HOY.minusDays(10), "08:00", "10:30");
    int pendiente = actividad(HOY.minusDays(9), "08:00", "10:00");
    assertThat(enviar(ruta() + "/certificado", ayudante, null).detalle()).isEqualTo("Falta el informe final del docente.");
    assertThat(informe(false, " ").error("comentario")).isNotEmpty();
    assertThat(informe(false, "Faltó varias semanas").cuerpo().get("faltante").asString()).contains("no fue favorable");
    assertThat(autorizar(id).estado()).isEqualTo(409);
    var r = informe(true, null);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(estado()).isEqualTo("FINALIZADA");
    assertThat(enviar(ruta() + "/certificado", ayudante, null).detalle()).isEqualTo("Falta la autorización del Decano.");

    String otroDecano = LlavesDePrueba.token(persona(), "DECANO", c -> c.claim("unidad", numero()));
    assertThat(obtener(RUTA + "/certificados", otroDecano).cuerpo().get("total").asInt()).isZero();
    assertThat(enviar(RUTA + "/certificados", otroDecano, Map.of("ayudantias", List.of(id))).estado()).isEqualTo(409);
    var lista = obtener(RUTA + "/certificados", decano).cuerpo();
    assertThat(lista.get("total").asInt()).isEqualTo(1);
    assertThat(lista.get("contenido").get(0).get("horas").asDouble()).isEqualTo(2.5);
    assertThat(lista.get("contenido").get(0).get("actividadesSinAprobar").asInt()).isEqualTo(1);
    assertThat(autorizar(id).estado()).isEqualTo(204);
    assertThat(autorizar(id).estado()).isEqualTo(409);
    assertThat(informe(false, "Cambio").detalle()).contains("ya fue autorizado");

    var intentos = IntStream.range(0, 4).mapToObj(i -> CompletableFuture.supplyAsync(() -> enviar(ruta() + "/certificado", ayudante, null))).toList();
    var codigos = intentos.stream().map(CompletableFuture::join).peek(x -> assertThat(x.estado()).as(x.cuerpo().toString()).isEqualTo(200)).map(x -> x.cuerpo().get("certificado").get("codigo").asString()).distinct().toList();
    assertThat(codigos).as("se emite una sola vez").hasSize(1);
    String texto = texto(descargar(ruta() + "/certificado", ayudante));
    assertThat(texto).contains("Versión uno", "2,5", codigos.getFirst());
    plantilla(2, "Versión dos");
    enviar(ruta() + "/certificado", ayudante, null);
    assertThat(texto(descargar(ruta() + "/certificado", ayudante))).as("el emitido no cambia").contains("Versión uno");
    assertThat(revisar(pendiente).detalle()).isEqualTo("El certificado ya se emitió con las horas aprobadas.");
    assertThat(obtener(RUTA + "/certificados?situacion=EMITIDO", decano).cuerpo().get("total").asInt()).isEqualTo(1);

    int anterior = id;
    preparar(HOY.minusDays(60), HOY.minusDays(1));
    informe(true, "Buen trabajo");
    assertThat(enviar(RUTA + "/certificados", decano, Map.of("ayudantias", List.of(id, anterior))).estado()).as("todas o ninguna").isEqualTo(409);
    assertThat(autorizar(id).estado()).isEqualTo(204);
    enviar(ruta() + "/certificado", ayudante, null);
    assertThat(texto(descargar(ruta() + "/certificado", ayudante))).as("la plantilla nueva se usa sin tocar el código").contains("Versión dos");
  }

  @Test
  @DisplayName("CU-45: el reporte de horas suma solo lo aprobado en el rango, y coincide con los registros")
  void reporteDeHoras() throws Exception {
    aprobada(HOY.minusDays(20), "08:00", "10:30");
    aprobada(HOY.minusDays(10), "14:00", "15:15");
    actividad(HOY.minusDays(9), "08:00", "12:00");
    aprobada(HOY.minusDays(3), "08:00", "09:00");
    plantilla("REPORTE_HORAS", 1, "<p>{estudiante}</p><p data-cada=\"actividades\">{fecha} {horario} {tema} = {horas}</p><p>Total: {total}.</p>");
    String ruta = ruta() + "/reporte-de-horas?desde=" + HOY.minusDays(20) + "&hasta=" + HOY.minusDays(5);
    for (String token : List.of(ayudante, responsable, coordinador, decano)) assertThat(obtener(ruta, token).estado()).isEqualTo(200);
    String texto = texto(descargar(ruta, ayudante));
    assertThat(texto).contains("= 2,5", "= 1,25", "Total: 3,75.").doesNotContain("= 4", "= 1\n");
    var suma = PROPIETARIO.sql("SELECT sum(horas) FROM ayudantia.actividad WHERE id_ayudantia = :id AND estado = 'APROBADA' AND fecha <= :hasta").param("id", id).param("hasta", HOY.minusDays(5))
        .query(java.math.BigDecimal.class).single();
    assertThat(suma).isEqualByComparingTo("3.75");
    assertThat(texto(descargar(ruta() + "/reporte-de-horas?desde=" + HOY + "&hasta=" + HOY, ayudante))).contains("Total: 0.");
    assertThat(obtener(ruta() + "/reporte-de-horas?desde=" + HOY + "&hasta=" + HOY.minusDays(1), ayudante).error("hasta")).contains("anterior al inicio");
    assertThat(obtener(ruta, LlavesDePrueba.token(estudiante(), "ESTUDIANTE")).estado()).isEqualTo(404);
  }

  @Test
  @DisplayName("CU-47: el historial reúne lo ocurrido en las ayudantías del estudiante, dentro del alcance de quien consulta")
  void historial() {
    incumplio(HOY.minusDays(2), "No asistió");
    terminar(renuncia, HOY, RESOLUCION, RENUNCIA);
    String ruta = RUTA + "/historial/" + estudiante;
    var hechos = obtener(ruta, coordinador).cuerpo();
    assertThat(hechos.valueStream().map(h -> h.get("tipo").asString())).containsExactlyInAnyOrder("FINALIZACION", "INCUMPLIMIENTO", "DESIGNACION");
    assertThat(hechos.valueStream().filter(h -> h.get("tipo").asString().equals("FINALIZACION")).findFirst().orElseThrow().get("detalle").asString()).startsWith("Renuncia");
    assertThat(hechos.valueStream().map(h -> h.get("fecha").asString()).toList()).isSortedAccordingTo(java.util.Comparator.reverseOrder());
    assertThat(obtener(ruta, decano).cuerpo()).hasSize(3);
    assertThat(obtener(ruta, coordinador(carrera(numero()))).cuerpo()).as("otra carrera").isEmpty();
    assertThat(obtener(ruta, ayudante).estado()).isEqualTo(403);
  }

  @Test
  @DisplayName("Cada rol ve solo el cierre de su alcance y las acciones que le corresponden")
  void alcance() {
    for (String token : List.of(ayudante, responsable, coordinador, decano)) assertThat(obtener(ruta() + "/cierre", token).estado()).isEqualTo(200);
    assertThat(obtener(ruta() + "/cierre", coordinador).cuerpo().get("acciones").get("causales").size()).isEqualTo(2);
    assertThat(obtener(ruta() + "/cierre", decano).cuerpo().get("acciones").get("causales").size()).isZero();
    assertThat(obtener(ruta() + "/cierre", LlavesDePrueba.token(estudiante(), "ESTUDIANTE")).estado()).isEqualTo(404);
    assertThat(obtener(RUTA, decano).cuerpo().get("total").asInt()).isEqualTo(1);
    assertThat(obtener(RUTA, LlavesDePrueba.token(persona(), "DECANO")).cuerpo().get("total").asInt()).as("sin facultad asignada").isZero();
    assertThat(obtener(RUTA + "/certificados", coordinador).estado()).isEqualTo(403);
    assertThat(terminar(renuncia, HOY, null, RENUNCIA, decano).estado()).isEqualTo(403);
    assertThat(enviar(ruta() + "/certificado", responsable, null).estado()).isEqualTo(403);
  }

  // --- Datos ---

  private static List<String> situaciones(JsonNode orden) {
    return orden.get("candidatos").valueStream().map(c -> c.get("idPostulacion").asInt() + " " + c.get("situacion").asString()).toList();
  }

  private Respuesta descartar(int postulacion, String motivo, Archivo documento) {
    return conArchivo(ruta() + "/reemplazos/" + postulacion + "/descarte", coordinador, Map.of("motivo", motivo), documento);
  }

  private String ruta() {
    return RUTA + "/" + id;
  }

  private int conRol(String rol, Integer carrera, Integer unidad) {
    int quien = persona();
    sql("INSERT INTO seguridad.usuario_rol VALUES (%d, %d, (SELECT id_rol FROM seguridad.rol WHERE codigo = '%s'), %s, %s, '%s', NULL, 1)", numero(), quien, rol, unidad, carrera, HOY.minusDays(1));
    return quien;
  }

  private int actividad(LocalDate fecha, String desde, String hasta) {
    return PROPIETARIO.sql("""
        INSERT INTO ayudantia.actividad (id_ayudantia, id_tipo_actividad, fecha, hora_inicio, hora_fin, modalidad, tema)
        VALUES (:id, (SELECT min(id_tipo_actividad) FROM ayudantia.tipo_actividad), :fecha, :desde::time, :hasta::time, 'PRESENCIAL', 'Tutoría') RETURNING id_actividad""")
        .param("id", id).param("fecha", fecha).param("desde", desde).param("hasta", hasta).query(Integer.class).single();
  }

  private void aprobada(LocalDate fecha, String desde, String hasta) {
    assertThat(revisar(actividad(fecha, desde, hasta)).estado()).isLessThan(300);
  }

  private Respuesta revisar(int actividad) {
    int revision = PROPIETARIO.sql("SELECT revision FROM ayudantia.actividad WHERE id_actividad = :id").param("id", actividad).query(Integer.class).single();
    return enviar(RUTA + "/actividades/revision", responsable, Map.of("decision", "APROBADA", "actividades", List.of(Map.of("id", actividad, "revision", revision))));
  }

  private Respuesta incumplio(LocalDate fecha, String descripcion) {
    return enviar(ruta() + "/incumplimientos", responsable, Map.of("fecha", fecha.toString(), "descripcion", descripcion));
  }

  private Respuesta informe(boolean favorable, String comentario) {
    var d = new HashMap<String, Object>(Map.of("favorable", favorable));
    d.put("comentario", comentario);
    return reemplazar(ruta() + "/informe-final", responsable, d);
  }

  private Respuesta autorizar(int cual) {
    return enviar(RUTA + "/certificados", decano, Map.of("ayudantias", List.of(cual)));
  }

  private Respuesta terminar(int causal, LocalDate fecha, Map<String, Object> resolucion, Archivo respaldo) {
    return terminar(causal, fecha, resolucion, respaldo, coordinador);
  }

  private Respuesta terminar(int causal, LocalDate fecha, Map<String, Object> resolucion, Archivo respaldo, String token) {
    var d = new HashMap<String, Object>(Map.of("idCausal", causal, "fecha", fecha.toString()));
    d.put("resolucion", resolucion);
    return conArchivo(ruta() + "/terminacion", token, d, respaldo);
  }

  private Map<String, Object> designacion(int postulacion, LocalDate inicio, Integer reemplaza) {
    var d = new HashMap<String, Object>(Map.of("idPostulacion", postulacion, "idModalidad", version, "horasSemanales", 6, "idDocente", docente, "fechaInicio", inicio.toString()));
    d.put("idReemplazaA", reemplaza);
    return d;
  }

  private String estado() {
    return PROPIETARIO.sql("SELECT estado FROM ayudantia.ayudantia WHERE id_ayudantia = :id").param("id", id).query(String.class).single();
  }

  /** El último que dejó una entidad de esta prueba, con la forma en que sale a los demás servicios. */
  private String ultimoEvento(String tipo) {
    String datos = PROPIETARIO.sql("SELECT datos->>'datos' FROM soporte.evento WHERE tipo = :tipo AND (datos->'datos'->>'idAyudantia')::int = :id ORDER BY id_evento DESC LIMIT 1")
        .param("tipo", tipo).param("id", id).query(String.class).single();
    return ((ObjectNode) json.readTree(Contratos.leer("eventos/" + tipo + ".v1.json"))).set("datos", json.readTree(datos)).toString();
  }

  /** Llega como la publica Concurso cuando cambia la plantilla vigente. */
  private void plantilla(int numero, String titulo) {
    plantilla("CERTIFICADO", numero, "<p>" + titulo + "</p><p>{estudiante}: {horas} h, {codigo}</p>");
  }

  private void plantilla(String tipo, int numero, String cuerpo) {
    ObjectNode e = (ObjectNode) json.readTree(Contratos.leer("eventos/plantilla.actualizada.v1.json"));
    int plantilla = numero();
    e.put("idEvento", UUID.randomUUID().toString()).put("secuencia", plantilla);
    ((ObjectNode) e.get("datos")).put("idPlantilla", plantilla).put("tipo", tipo).put("numeroVersion", numero)
        .put("contenido", "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>C</title></head><body>" + cuerpo + "</body></html>");
    rabbit.send(Topologia.INTERCAMBIO, Topologia.PLANTILLA_ACTUALIZADA, MessageBuilder.withBody(e.toString().getBytes(StandardCharsets.UTF_8)).build());
    await().atMost(Duration.ofSeconds(10)).until(() -> PROPIETARIO.sql("SELECT EXISTS (SELECT 1 FROM normativa.plantilla_documento WHERE id_plantilla = :id)").param("id", plantilla).query(Boolean.class).single());
  }

  private byte[] descargar(String ruta, String token) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.get(ruta).header("Authorization", "Bearer " + token)).andReturn().getResponse().getContentAsByteArray();
  }

  private static String texto(byte[] pdf) throws IOException {
    try (var d = Loader.loadPDF(pdf)) {
      return new PDFTextStripper().getText(d);
    }
  }
}
