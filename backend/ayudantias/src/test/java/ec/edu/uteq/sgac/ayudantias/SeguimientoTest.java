package ec.edu.uteq.sgac.ayudantias;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** CU-34 a CU-39: planificación, actividades, horas e informes de una ayudantía (RF-028 a RF-033). */
class SeguimientoTest extends PruebaDeAyudantias {
  private static final LocalDate MES = HOY.withDayOfMonth(1).minusMonths(1);
  private static final LocalDate LUNES = MES.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
  private static final Archivo HOJA = new Archivo("asistencia.pdf", "%PDF-1.4 hoja".getBytes(StandardCharsets.US_ASCII));
  private int unidad;
  private int docente;
  private int estudiante;
  private int id;
  private String ayudante;
  private String responsable;
  private String ruta;

  @BeforeEach
  void designada() {
    unidad = numero();
    int carrera = carrera(unidad);
    int version = version();
    int convocatoria = convocatoria(carrera, periodo(MES, HOY.plusDays(90)), version);
    docente = docente(unidad);
    estudiante = estudiante();
    id = ayudantia(postulacion(oferta(convocatoria, asignatura(carrera), version, 1), estudiante, "GANADORA", 1), version, docente, MES);
    ayudante = LlavesDePrueba.token(estudiante, "ESTUDIANTE");
    responsable = LlavesDePrueba.token(docente, "DOCENTE");
    ruta = RUTA + "/" + id;
  }

  @Test
  @DisplayName("RF-028: guarda la semana completa y rechaza la que se cruza o supera las horas asignadas")
  void planificar() {
    var r = planificar(LUNES, sesion(LUNES, "08:00", "10:00"), sesion(LUNES, "10:00", "12:30"), sesion(LUNES.plusDays(2), "08:00", "10:00"));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("sesiones").size()).isEqualTo(3);
    assertThat(r.cuerpo().get("sesiones").get(0).get("horaInicio").asString()).isEqualTo("08:00");
    r = planificar(LUNES, sesion(LUNES, "08:00", "10:00"), sesion(LUNES, "09:30", "11:00"));
    assertThat(r.error("sesiones[1].horaInicio")).isEqualTo("Se cruza con la actividad de 08:00 a 10:00 del mismo día.");
    r = planificar(LUNES, sesion(LUNES, "08:00", "12:00"), sesion(LUNES.plusDays(1), "08:00", "11:00"));
    assertThat(r.estado()).isEqualTo(409);
    assertThat(r.detalle()).isEqualTo("La semana suma 7 horas y tienes asignadas 6,5.");
    r = planificar(LUNES, sesion(LUNES.plusDays(7), "08:00", "10:00"), sesion(LUNES, "10:00", "09:00"), Map.of("actividadPrevista", " "));
    assertThat(r.cuerpo().get("errores").propertyNames()).containsExactlyInAnyOrder("sesiones[0].fecha", "sesiones[1].horaFin", "sesiones[2].fecha", "sesiones[2].horaInicio", "sesiones[2].horaFin",
        "sesiones[2].actividadPrevista");
    assertThat(obtener(ruta + "/planificacion?dia=" + LUNES.plusDays(3), responsable).cuerpo().get("sesiones").size()).as("lo rechazado no cambia lo guardado").isEqualTo(3);
    assertThat(planificar(LUNES.minusDays(60), sesion(LUNES.minusDays(60), "08:00", "09:00")).estado()).isEqualTo(409);
  }

  @Test
  @DisplayName("RF-029: registra con evidencias, valida los datos y no admite dos actividades a la misma hora")
  void registrar() {
    var planificada = planificar(LUNES, sesion(LUNES, "08:00", "10:00"), sesion(LUNES.plusDays(1), "08:00", "10:00")).cuerpo().get("sesiones");
    var datos = con(actividad(LUNES, "08:00", "10:00"), "idSesion", planificada.get(0).get("id").asInt());
    var r = registrar(datos, HOJA, new Archivo("foto.jpg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1}));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    assertThat(r.cuerpo().get("estado").asString()).isEqualTo("PENDIENTE");
    assertThat(r.cuerpo().get("horas").asDouble()).isEqualTo(2);
    assertThat(r.cuerpo().get("evidencias").valueStream().map(e -> e.get("nombre").asString())).containsExactly("asistencia.pdf", "foto.jpg");
    int actividad = r.cuerpo().get("id").asInt();
    int evidencia = r.cuerpo().get("evidencias").get(0).get("id").asInt();
    assertThat(obtener(RUTA + "/actividades/" + actividad + "/evidencias/" + evidencia, responsable).estado()).isEqualTo(200);
    assertThat(registrar(con(actividad(LUNES.plusDays(3), "08:00", "10:00"), "idSesion", planificada.get(0).get("id").asInt())).estado()).as("esa planificada ya se registró").isEqualTo(409);

    var semana = planificar(LUNES, sesion(LUNES.plusDays(2), "15:00", "16:00")).cuerpo().get("sesiones");
    assertThat(semana.valueStream().map(s -> s.get("registrada").asBoolean())).as("la registrada se conserva al volver a planificar").containsExactly(true, false);

    long antes = archivosEn("evidencias");
    r = registrar(actividad(LUNES, "09:00", "11:00"));
    assertThat(r.error("horaInicio")).isEqualTo("Ya registraste una actividad de 08:00 a 10:00 ese día.");
    assertThat(registrar(actividad(HOY.plusDays(2), "09:00", "11:00")).error("fecha")).isEqualTo("No puede ser una fecha futura.");
    assertThat(registrar(actividad(MES.minusDays(1), "09:00", "11:00")).error("fecha")).startsWith("Debe estar entre el");
    assertThat(registrar(Map.of()).cuerpo().get("errores").propertyNames()).containsExactlyInAnyOrder("fecha", "horaInicio", "horaFin", "modalidad", "idTipoActividad", "tema");
    r = registrar(actividad(LUNES, "15:00", "16:00"), HOJA, new Archivo("falso.pdf", "no es un PDF".getBytes(StandardCharsets.US_ASCII)));
    assertThat(r.error("archivos[1]")).contains("válido");
    assertThat(registrar(actividad(LUNES, "15:00", "16:00"), HOJA, HOJA, HOJA, HOJA, HOJA, HOJA).error("archivos")).contains("5 archivos");
    assertThat(archivosEn("evidencias")).as("lo rechazado no deja archivos").isEqualTo(antes);
  }

  @Test
  @DisplayName("RF-030 y RF-031: solo lo aprobado suma horas; lo observado se corrige y vuelve a esperar")
  void validar() {
    int a = nueva(LUNES, "08:00", "10:00", HOJA);
    int b = nueva(LUNES.plusDays(1), "08:00", "09:30");
    int c = nueva(LUNES.plusDays(8), "08:00", "11:00");
    planificar(LUNES, sesion(LUNES, "08:00", "10:00"));
    assertThat(obtener(RUTA + "/actividades?estado=PENDIENTE", responsable).cuerpo().get("contenido").valueStream().map(x -> x.get("id").asInt())).as("primero la más antigua").containsExactly(a, b, c);
    assertThat(revisar(responsable, "APROBADA", null, a, b).estado()).isEqualTo(204);
    assertThat(revisar(responsable, "OBSERVADA", " ", c).error("observacion")).isEqualTo("Escribe la observación para el ayudante.");
    assertThat(revisar(responsable, "OBSERVADA", "Falta la hoja firmada.", c).estado()).isEqualTo(204);
    var avance = obtener(ruta + "/avance", ayudante).cuerpo();
    assertThat(List.of(avance.get("planificadas").asDouble(), avance.get("registradas").asDouble(), avance.get("aprobadas").asDouble())).containsExactly(2.0, 6.5, 3.5);
    assertThat(avance.get("semanas").size()).isEqualTo(2);

    var observada = obtener(RUTA + "/actividades/" + c, ayudante).cuerpo();
    assertThat(observada.get("observacion").asString()).isEqualTo("Falta la hoja firmada.");
    assertThat(observada.get("editable").asBoolean()).isTrue();
    var corregida = con(actividad(LUNES.plusDays(8), "08:00", "10:30"), "revision", observada.get("revision").asInt());
    var r = conArchivos(HttpMethod.PUT, RUTA + "/actividades/" + c, ayudante, corregida, List.of(HOJA));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("estado").asString()).isEqualTo("PENDIENTE");
    assertThat(r.cuerpo().get("evidencias").size()).isEqualTo(1);
    assertThat(conArchivos(HttpMethod.PUT, RUTA + "/actividades/" + c, ayudante, corregida, List.of()).estado()).as("con una lectura anterior").isEqualTo(409);
    var aprobada = con(actividad(LUNES, "08:00", "12:00"), "revision", 1);
    assertThat(conArchivos(HttpMethod.PUT, RUTA + "/actividades/" + a, ayudante, aprobada, List.of()).detalle()).isEqualTo("El docente ya aprobó esta actividad.");
    assertThat(revisar(responsable, "OBSERVADA", "La hora no coincide.", a).detalle()).as("lo aprobado es definitivo").endsWith("ya está aprobada y no puede cambiar.");
    assertThatThrownBy(() -> sql("UPDATE ayudantia.actividad SET estado = 'OBSERVADA', observacion = 'x' WHERE id_actividad = %d", a)).as("tampoco en la base").hasMessageContaining("no pasa de APROBADA a OBSERVADA");
    assertThat(obtener(ruta + "/avance", responsable).cuerpo().get("aprobadas").asDouble()).as("RN-21: las horas validadas no bajan").isEqualTo(3.5);
    assertThat(PROPIETARIO.sql("SELECT count(*) FROM soporte.auditoria WHERE tabla = 'ayudantia.actividad' AND id_registro = :id::text AND id_usuario = :docente").param("id", b).param("docente", docente)
        .query(Integer.class).single()).as("cada una queda en la auditoría con quien la revisó").isEqualTo(1);
  }

  @Test
  @DisplayName("Dos revisiones a la vez de lo mismo: se guarda una, completa")
  void revisionSimultanea() {
    int a = nueva(LUNES, "08:00", "10:00");
    int b = nueva(LUNES.plusDays(1), "08:00", "10:00");
    var aprobar = CompletableFuture.supplyAsync(() -> revisar(responsable, "APROBADA", null, new int[][] {{a, 0}, {b, 0}}));
    var observar = CompletableFuture.supplyAsync(() -> revisar(responsable, "OBSERVADA", "Revisa la hora.", new int[][] {{b, 0}, {a, 0}}));
    assertThat(Stream.of(aprobar.join(), observar.join()).map(Respuesta::estado)).containsExactlyInAnyOrder(204, 409);
    assertThat(obtener(RUTA + "/actividades/" + a, ayudante).cuerpo().get("estado")).isEqualTo(obtener(RUTA + "/actividades/" + b, ayudante).cuerpo().get("estado"));
  }

  @Test
  @DisplayName("RF-032 y RF-033: el informe lista exactamente lo aprobado, se observa, se corrige, se aprueba y avisa")
  void informe() {
    int a = nueva(LUNES, "08:00", "10:00");
    int b = nueva(LUNES.plusDays(1), "08:00", "10:00");
    revisar(responsable, "APROBADA", null, a);
    var periodos = obtener(ruta + "/informes", ayudante).cuerpo().get("periodos");
    assertThat(periodos.size()).isEqualTo(2);
    assertThat(periodos.get(0).get("terminado").asBoolean()).isEqualTo(HOY.equals(HOY.with(TemporalAdjusters.lastDayOfMonth())));
    var anterior = periodos.get(1);
    assertThat(anterior.get("hasta").asString()).isEqualTo(MES.with(TemporalAdjusters.lastDayOfMonth()).toString());
    assertThat(List.of(anterior.get("aprobadas").asInt(), anterior.get("sinAprobar").asInt())).containsExactly(1, 1);

    assertThat(enviar(ruta + "/informes", ayudante, Map.of("desde", MES.plusDays(1).toString(), "resumen", " ")).cuerpo().get("errores").propertyNames()).containsExactlyInAnyOrder("desde", "resumen");
    var r = enviar(ruta + "/informes", ayudante, Map.of("desde", MES.toString(), "resumen", "Se dieron tutorías."));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    int informe = r.cuerpo().get("id").asInt();
    var lista = obtener(RUTA + "/informes?estado=ENVIADO", responsable).cuerpo();
    assertThat(lista.get("total").asInt()).isEqualTo(1);
    assertThat(lista.get("contenido").get(0).get("horas").asDouble()).isEqualTo(2);
    assertThat(obtener(RUTA + "/informes", LlavesDePrueba.token(docente(unidad), "DOCENTE")).cuerpo().get("total").asInt()).isZero();
    assertThat(actividades(informe)).containsExactly(a);
    assertThat(enviar(ruta + "/informes", ayudante, Map.of("desde", MES.toString(), "resumen", "Otro")).estado()).isEqualTo(409);
    revisar(responsable, "APROBADA", null, b);
    assertThat(actividades(informe)).as("lo que se aprueba después también entra").containsExactly(a, b);

    assertThat(revisarInforme(informe, "OBSERVADO", "").error("observacion")).isNotEmpty();
    assertThat(revisarInforme(informe, "OBSERVADO", "Agrega las novedades.").estado()).isEqualTo(200);
    int tardia = nueva(LUNES.plusDays(2), "08:00", "10:00");
    int revision = obtener(RUTA + "/informes/" + informe, ayudante).cuerpo().get("revision").asInt();
    assertThat(reemplazar(RUTA + "/informes/" + informe, ayudante, Map.of("resumen", "Con novedades.", "revision", revision)).cuerpo().get("estado").asString()).isEqualTo("ENVIADO");
    revisar(responsable, "OBSERVADA", "No corresponde a la asignatura.", tardia);
    assertThat(revisarInforme(informe, "APROBADO", null, 1).cuerpo().get("revisor").asString()).endsWith("Apellido" + docente);
    assertThat(actividades(informe)).containsExactly(a, b);

    var eventos = PROPIETARIO.sql("SELECT datos->>'datos' FROM soporte.evento WHERE tipo = :tipo AND id_entidad = :id ORDER BY id_evento").param("tipo", Topologia.INFORME_REVISADO).param("id", informe)
        .query(String.class).list().stream().map(json::readTree).toList();
    assertThat(eventos.stream().map(e -> e.get("decision").asString())).containsExactly("OBSERVADO", "APROBADO");
    assertThat(eventos.getFirst().get("destinatarios").toString()).isEqualTo("[" + estudiante + "]");
    String ejemplo = "eventos/informe.revisado.v1.json";
    Contratos.comprobarEvento(ejemplo, ((ObjectNode) json.readTree(Contratos.leer(ejemplo))).set("datos", eventos.getFirst()).toString());
  }

  @Test
  @DisplayName("RF-033: el informe no se aprueba con actividades pendientes y, aprobado, es definitivo")
  void informeAprobado() {
    int a = nueva(LUNES, "08:00", "10:00");
    int b = nueva(LUNES.plusDays(1), "08:00", "10:00");
    int c = nueva(LUNES.plusDays(2), "08:00", "10:00");
    int informe = enviar(ruta + "/informes", ayudante, Map.of("desde", MES.toString(), "resumen", "Se dieron tutorías.")).cuerpo().get("id").asInt();
    assertThat(revisarInforme(informe, "APROBADO", null).detalle()).isEqualTo("Valida primero las 3 actividades pendientes de este período.");
    revisar(responsable, "APROBADA", null, a);
    revisar(responsable, "OBSERVADA", "Falta la hoja firmada.", b);
    assertThat(revisarInforme(informe, "APROBADO", null).detalle()).isEqualTo("Valida primero la actividad pendiente de este período.");
    int d = nueva(LUNES.plusDays(3), "08:00", "10:00");
    assertThat(actividades(informe)).as("enviado y sin aprobar, se sigue registrando y validando").containsExactly(a);
    revisar(responsable, "APROBADA", null, c, d);
    if (!HOY.equals(HOY.withDayOfMonth(1))) nueva(HOY.withDayOfMonth(1), "08:00", "10:00");
    assertThat(obtener(RUTA + "/informes/" + informe, responsable).cuerpo().get("observadas").asInt()).isEqualTo(1);
    assertThat(revisarInforme(informe, "APROBADO", null).detalle()).as("sin confirmarlo").isEqualTo("Hay 1 actividad observada en este período. Si apruebas ahora, no se sumará.");
    int e = nueva(LUNES.plusDays(4), "08:00", "10:00");
    revisar(responsable, "OBSERVADA", "Falta la hoja firmada.", e);
    assertThat(revisarInforme(informe, "APROBADO", null, 1).detalle()).as("confirmó menos de las que hay").isEqualTo("Hay 2 actividades observadas en este período. Si apruebas ahora, no se sumarán.");
    assertThat(obtener(RUTA + "/actividades/" + b, ayudante).cuerpo().get("editable").asBoolean()).as("antes de aprobar el informe se puede corregir").isTrue();
    assertThat(revisarInforme(informe, "APROBADO", null, 2).estado()).as("lo de otro período no lo impide").isEqualTo(200);

    assertThat(revisarInforme(informe, "OBSERVADO", "Agrega las novedades.").detalle()).isEqualTo("El informe ya está aprobado y no puede cambiar.");
    assertThatThrownBy(() -> sql("UPDATE ayudantia.informe_labores SET estado = 'OBSERVADO', observacion = 'x' WHERE id_informe = %d", informe)).as("tampoco en la base").hasMessageContaining("no pasa de APROBADO a OBSERVADO");
    String aprobado = "El informe de " + MES.getMonth().getDisplayName(TextStyle.FULL, Locale.of("es")) + " ya está aprobado: ";
    assertThat(registrar(actividad(LUNES.plusDays(4), "15:00", "16:00")).error("fecha")).isEqualTo(aprobado + "registra la actividad con su fecha real o consulta con tu docente.");
    var cerrada = obtener(RUTA + "/actividades/" + b, ayudante).cuerpo();
    String cierre = aprobado + "esta actividad quedó observada y no se suma.";
    assertThat(cerrada.get("cierre").asString()).isEqualTo(cierre);
    assertThat(cerrada.get("editable").asBoolean()).isFalse();
    for (LocalDate fecha : List.of(LUNES.plusDays(1), HOY)) {
      var datos = con(actividad(fecha, "00:00", "00:30"), "revision", cerrada.get("revision").asInt());
      var r = conArchivos(HttpMethod.PUT, RUTA + "/actividades/" + b, ayudante, datos, List.of());
      assertThat(List.of(r.estado(), r.detalle())).as("no se corrige, tampoco con otra fecha").containsExactly(409, cierre);
    }
    assertThat(obtener(ruta + "/avance", ayudante).cuerpo().get("aprobadas").asDouble()).as("solo suman las aprobadas").isEqualTo(6);
    assertThat(actividades(informe)).containsExactly(a, c, d);
  }

  @Test
  @DisplayName("RNF-019: el docente solo ve a sus ayudantes; al cambiarlo, lo pendiente pasa al nuevo")
  void alcance() {
    int a = nueva(LUNES, "08:00", "10:00");
    int nuevo = docente(unidad);
    String otro = LlavesDePrueba.token(nuevo, "DOCENTE");
    String ajeno = LlavesDePrueba.token(estudiante(), "ESTUDIANTE");
    assertThat(obtener(RUTA, responsable).cuerpo().get("contenido").get(0).get("actividadesPorRevisar").asInt()).isEqualTo(1);
    for (String token : List.of(otro, ajeno)) {
      assertThat(obtener(RUTA + "/actividades", token).cuerpo().get("total").asInt()).isZero();
      for (String x : List.of(ruta, ruta + "/avance", ruta + "/planificacion", ruta + "/informes", RUTA + "/actividades/" + a)) assertThat(obtener(x, token).estado()).as(x).isEqualTo(404);
    }
    assertThat(revisar(otro, "APROBADA", null, new int[][] {{a, 0}}).estado()).isEqualTo(404);
    assertThat(revisar(ayudante, "APROBADA", null, a).estado()).isEqualTo(403);
    assertThat(conArchivos(HttpMethod.POST, ruta + "/actividades", ajeno, actividad(LUNES, "15:00", "16:00"), List.of()).estado()).isEqualTo(404);
    sql("""
        UPDATE ayudantia.asignacion_docente SET hasta = '%2$s', motivo_cambio = 'Licencia' WHERE id_ayudantia = %1$d;
        INSERT INTO ayudantia.asignacion_docente (id_ayudantia, id_docente, desde) VALUES (%1$d, %3$d, '%2$s')""", id, HOY, nuevo);
    assertThat(obtener(RUTA, responsable).cuerpo().get("total").asInt()).isZero();
    assertThat(revisar(responsable, "APROBADA", null, new int[][] {{a, 0}}).estado()).isEqualTo(404);
    assertThat(revisar(otro, "APROBADA", null, a).estado()).isEqualTo(204);
  }

  @Test
  @DisplayName("Sin una ayudantía activa no se planifica, registra ni informa")
  void terminada() {
    int causal = numero();
    sql("INSERT INTO normativa.causal_terminacion SELECT %d, id_version, 'FINALIZACION', 'Renuncia', 1 FROM seleccion.convocatoria JOIN seleccion.oferta USING (id_convocatoria) JOIN seleccion.postulacion USING (id_oferta) JOIN ayudantia.ayudantia USING (id_postulacion) WHERE id_ayudantia = %d", causal, id);
    PROPIETARIO.sql("""
        WITH r AS (INSERT INTO soporte.resolucion (organo, numero, fecha) VALUES ('Consejo Directivo', 'R-%2$d', '%3$s') RETURNING id_resolucion),
             t AS (INSERT INTO ayudantia.terminacion (id_ayudantia, id_causal, fecha, id_resolucion, id_registrada_por) SELECT %1$d, %2$d, '%3$s', id_resolucion, %4$d FROM r RETURNING id_ayudantia)
        UPDATE ayudantia.ayudantia SET estado = 'FINALIZADA_ANTICIPADA' WHERE id_ayudantia IN (SELECT id_ayudantia FROM t)""".formatted(id, causal, HOY.minusDays(1), docente)).update();
    assertThat(planificar(LUNES, sesion(LUNES, "08:00", "10:00")).detalle()).isEqualTo("Tu ayudantía ya no está activa.");
    assertThat(registrar(actividad(LUNES, "08:00", "10:00")).estado()).isEqualTo(409);
    assertThat(enviar(ruta + "/informes", ayudante, Map.of("desde", MES.toString(), "resumen", "x")).estado()).isEqualTo(409);
    assertThat(obtener(ruta + "/avance", ayudante).estado()).isEqualTo(200);
  }

  private Respuesta planificar(LocalDate semana, Map<?, ?>... sesiones) {
    return reemplazar(ruta + "/planificacion/" + semana, ayudante, List.of(sesiones));
  }

  private static Map<String, Object> sesion(LocalDate fecha, String inicio, String fin) {
    return Map.of("fecha", fecha.toString(), "horaInicio", inicio, "horaFin", fin, "actividadPrevista", "Tutoría de normalización", "lugar", "Laboratorio 2");
  }

  private static Map<String, Object> actividad(LocalDate fecha, String inicio, String fin) {
    return Map.of("fecha", fecha.toString(), "horaInicio", inicio, "horaFin", fin, "modalidad", "PRESENCIAL", "idTipoActividad", 1, "tema", "Normalización", "numAsistentes", 12);
  }

  private static Map<String, Object> con(Map<String, Object> datos, String campo, Object valor) {
    var d = new HashMap<>(datos);
    d.put(campo, valor);
    return d;
  }

  private Respuesta registrar(Map<String, Object> datos, Archivo... archivos) {
    return conArchivos(HttpMethod.POST, ruta + "/actividades", ayudante, datos, List.of(archivos));
  }

  private int nueva(LocalDate fecha, String inicio, String fin, Archivo... archivos) {
    var r = registrar(actividad(fecha, inicio, fin), archivos);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    return r.cuerpo().get("id").asInt();
  }

  /** Con la revisión actual de cada actividad. */
  private Respuesta revisar(String token, String decision, String observacion, int... ids) {
    return revisar(token, decision, observacion, IntStream.of(ids).mapToObj(x -> new int[] {x, PROPIETARIO.sql("SELECT revision FROM ayudantia.actividad WHERE id_actividad = " + x).query(Integer.class).single()})
        .toArray(int[][]::new));
  }

  private Respuesta revisar(String token, String decision, String observacion, int[][] actividades) {
    var d = new HashMap<String, Object>(Map.of("decision", decision, "actividades", Stream.of(actividades).map(x -> Map.of("id", x[0], "revision", x[1])).toList()));
    d.put("observacion", observacion);
    return enviar(RUTA + "/actividades/revision", token, d);
  }

  private Respuesta revisarInforme(int informe, String decision, String observacion) {
    return revisarInforme(informe, decision, observacion, null);
  }

  private Respuesta revisarInforme(int informe, String decision, String observacion, Integer observadas) {
    var d = new HashMap<String, Object>(Map.of("decision", decision, "revision", obtener(RUTA + "/informes/" + informe, responsable).cuerpo().get("revision").asInt()));
    d.put("observacion", observacion);
    d.put("observadas", observadas);
    return enviar(RUTA + "/informes/" + informe + "/revision", responsable, d);
  }

  private List<Integer> actividades(int informe) {
    return obtener(RUTA + "/informes/" + informe, responsable).cuerpo().get("actividades").valueStream().map((JsonNode x) -> x.get("id").asInt()).toList();
  }
}
