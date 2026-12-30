package ec.edu.uteq.sgac.ayudantias;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** CU-31 y CU-33: designar al ganador y cambiar a su docente responsable (RF-027, RF-062; RN-12 a RN-14). */
class DesignacionTest extends PruebaDeAyudantias {
  private static final LocalDate FIN = HOY.plusDays(90);
  private int unidad;
  private int carrera;
  private int periodo;
  private int version;
  private int convocatoria;
  private int asignatura;
  private int oferta;
  private int docente;
  private int estudiante;
  private int ganadora;
  private String coordinador;

  @BeforeEach
  void resultadosPublicados() {
    unidad = numero();
    carrera = carrera(unidad);
    periodo = periodo(HOY.minusDays(20), FIN);
    version = version();
    convocatoria = convocatoria(carrera, periodo, version);
    asignatura = asignatura(carrera);
    oferta = oferta(convocatoria, asignatura, version, 1);
    docente = docente(unidad);
    sql("INSERT INTO academico.responsable_asignatura VALUES (%d, %d, %d, %d, 1)", numero(), asignatura, periodo, docente);
    estudiante = estudiante();
    ganadora = postulacion(oferta, estudiante, "GANADORA", 1);
    coordinador = coordinador(carrera);
  }

  @Test
  @DisplayName("Propone al ganador con los datos de la convocatoria, lo designa y el estudiante ve su ayudantía")
  void designar() {
    int noGanadora = postulacion(oferta, estudiante(), "NO_GANADORA", 2);
    var lista = obtener(RUTA + "/por-designar", coordinador).cuerpo();
    assertThat(lista.get("contenido").valueStream().map(p -> p.get("idPostulacion").asInt())).containsExactly(ganadora);
    assertThat(obtener(RUTA + "/por-designar/" + noGanadora, coordinador).estado()).isEqualTo(404);
    var p = obtener(RUTA + "/por-designar/" + ganadora, coordinador).cuerpo();
    assertThat(p.get("idDocente").asInt()).as("el responsable de la asignatura").isEqualTo(docente);
    assertThat(p.get("horasSemanales").asDouble()).isEqualTo(6.5);
    assertThat(p.get("fechaInicio").asString()).isEqualTo(HOY.toString());
    assertThat(p.get("modalidades").valueStream().map(m -> m.get("nombre").asString())).as("no declaró práctica laboral").containsExactly("Docencia");
    assertThat(p.get("impedimento").isNull()).isTrue();

    String token = LlavesDePrueba.token(estudiante, "ESTUDIANTE");
    assertThat(obtener(RUTA, token).cuerpo().get("total").asInt()).isZero();
    var r = enviar(RUTA, coordinador, designacion(ganadora));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    assertThat(r.cuerpo().get("estado").asString()).isEqualTo("ACTIVA");
    assertThat(r.cuerpo().get("docente").asString()).endsWith("Apellido" + docente);
    assertThat(obtener(RUTA + "/por-designar", coordinador).cuerpo().get("total").asInt()).isZero();
    assertThat(enviar(RUTA, coordinador, designacion(ganadora)).estado()).as("ya fue designada").isEqualTo(404);

    var suya = obtener(RUTA, token).cuerpo().get("contenido").get(0);
    var detalle = obtener(RUTA + "/" + suya.get("id").asInt(), token).cuerpo();
    assertThat(detalle.get("horasSemanales").asDouble()).isEqualTo(6.5);
    assertThat(detalle.get("cambio").isNull()).isTrue();
  }

  @Test
  @DisplayName("Rechaza horas fuera del rango, otra modalidad, un docente de otra facultad y fechas fuera del período, todo a la vez")
  void datosNoValidos() {
    var d = designacion(ganadora);
    d.put("horasSemanales", 10.5);
    d.put("idDocente", docente(numero()));
    d.put("fechaInicio", FIN.plusDays(1).toString());
    var r = enviar(RUTA, coordinador, d);
    assertThat(r.estado()).isEqualTo(400);
    assertThat(r.error("horasSemanales")).isEqualTo("Para docencia deben ser entre 5 y 10.");
    assertThat(r.error("idDocente")).isNotEmpty();
    assertThat(r.error("fechaInicio")).startsWith("Debe estar dentro del período");
    d.put("horasSemanales", 5.25);
    assertThat(enviar(RUTA, coordinador, d).error("horasSemanales")).isEqualTo("Usa como máximo un decimal.");
    d.put("idModalidad", version + 1);
    assertThat(enviar(RUTA, coordinador, d).error("idModalidad")).as("no se verificaron los requisitos de la práctica laboral").isNotEmpty();
    var vacia = enviar(RUTA, coordinador, Map.of("idPostulacion", ganadora));
    assertThat(vacia.cuerpo().get("errores").propertyNames()).containsExactlyInAnyOrder("idModalidad", "horasSemanales", "idDocente", "fechaInicio");
    sql("UPDATE seleccion.postulacion SET practica_laboral = true WHERE id_postulacion = %d", ganadora);
    d = designacion(ganadora);
    d.put("idModalidad", version + 1);
    d.put("horasSemanales", 20);
    assertThat(enviar(RUTA, coordinador, d).estado()).isEqualTo(201);
  }

  @Test
  @DisplayName("Una persona tiene una sola ayudantía activa por período, aunque gane dos asignaturas")
  void unaPorPeriodo() {
    int otra = postulacion(oferta(convocatoria, asignatura(carrera), version, 1), estudiante, "GANADORA", 1);
    assertThat(aLaVez(ganadora, otra)).containsExactlyInAnyOrder(201, 409);
    int pendiente = obtener(RUTA + "/por-designar", coordinador).cuerpo().get("contenido").get(0).get("idPostulacion").asInt();
    assertThat(obtener(RUTA + "/por-designar/" + pendiente, coordinador).cuerpo().get("impedimento").asString()).isEqualTo("Ya tiene una ayudantía activa en este período.");
    int despues = convocatoria(carrera, periodo(FIN.plusDays(1), FIN.plusDays(120)), version);
    int siguiente = postulacion(oferta(despues, asignatura, version, 1), estudiante, "GANADORA", 1);
    var d = designacion(siguiente);
    d.put("fechaInicio", FIN.plusDays(1).toString());
    assertThat(enviar(RUTA, coordinador, d).estado()).as("en otro período sí puede").isEqualTo(201);
  }

  @Test
  @DisplayName("Dos designaciones a la vez para un cupo: solo una se registra")
  void unCupo() {
    int otra = postulacion(oferta, estudiante(), "GANADORA", 2);
    assertThat(aLaVez(ganadora, otra)).containsExactlyInAnyOrder(201, 409);
    assertThat(PROPIETARIO.sql("SELECT count(*) FROM ayudantia.ayudantia JOIN seleccion.postulacion USING (id_postulacion) WHERE id_oferta = " + oferta).query(Integer.class).single()).isEqualTo(1);
  }

  @Test
  @DisplayName("Si el resultado se corrige después, la ayudantía lo indica al coordinador")
  void resultadoCorregido() {
    int id = enviar(RUTA, coordinador, designacion(ganadora)).cuerpo().get("id").asInt();
    sql("UPDATE seleccion.postulacion SET estado = 'NO_GANADORA' WHERE id_postulacion = %d", ganadora);
    assertThat(obtener(RUTA + "/" + id, coordinador).cuerpo().get("resultadoCorregido").asBoolean()).isTrue();
    int nueva = postulacion(oferta, estudiante(), "GANADORA", 1);
    assertThat(enviar(RUTA, coordinador, designacion(nueva)).detalle()).isEqualTo("Los cupos de la asignatura ya están ocupados.");
  }

  @Test
  @DisplayName("Cambia al docente desde una fecha, con motivo, y conserva al anterior")
  void cambioDeDocente() {
    int id = enviar(RUTA, coordinador, designacion(ganadora)).cuerpo().get("id").asInt();
    int nuevo = docente(unidad);
    String ruta = RUTA + "/" + id + "/docentes";
    var r = enviar(ruta, coordinador, Map.of("idDocente", docente, "desde", HOY.toString(), "motivo", " "));
    assertThat(r.error("idDocente")).as("es el mismo").isNotEmpty();
    assertThat(r.error("desde")).startsWith("Debe estar entre el");
    assertThat(r.error("motivo")).isEqualTo("Escribe el motivo del cambio.");
    r = enviar(ruta, coordinador, Map.of("idDocente", nuevo, "desde", HOY.plusDays(10).toString(), "motivo", "Licencia"));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("docente").asString()).as("hasta esa fecha sigue el anterior").endsWith("Apellido" + docente);
    assertThat(r.cuerpo().get("docentes").valueStream().map(JsonNode::toString).toList()).hasSize(2);
    assertThat(r.cuerpo().get("docentes").get(0).get("motivo").asString()).isEqualTo("Licencia");
    assertThat(r.cuerpo().get("cambio").get("desde").asString()).isEqualTo(HOY.plusDays(11).toString());
    var suya = obtener(RUTA + "/" + id, LlavesDePrueba.token(estudiante, "ESTUDIANTE")).cuerpo();
    assertThat(suya.get("docentes").get(0).get("motivo").isNull()).as("el motivo es para el coordinador").isTrue();
  }

  @Test
  @DisplayName("Cada coordinador trabaja con su carrera y cada estudiante con lo suyo; nadie más designa")
  void permisos() {
    String ajeno = coordinador(carrera(unidad));
    assertThat(enviar(RUTA, ajeno, designacion(ganadora)).estado()).isEqualTo(404);
    int id = enviar(RUTA, coordinador, designacion(ganadora)).cuerpo().get("id").asInt();
    assertThat(obtener(RUTA + "/" + id, ajeno).estado()).isEqualTo(404);
    assertThat(enviar(RUTA + "/" + id + "/docentes", ajeno, Map.of()).estado()).isEqualTo(404);
    assertThat(obtener(RUTA + "/" + id, LlavesDePrueba.token(estudiante(), "ESTUDIANTE")).estado()).isEqualTo(404);
    assertThat(enviar(RUTA, LlavesDePrueba.token(estudiante, "ESTUDIANTE"), designacion(ganadora)).estado()).isEqualTo(403);
    assertThat(obtener(RUTA, LlavesDePrueba.token(docente, "DOCENTE")).cuerpo().get("total").asInt()).isEqualTo(1);
    assertThat(obtener(RUTA + "/por-designar", LlavesDePrueba.token(docente, "DOCENTE")).estado()).isEqualTo(403);
    assertThat(obtener(RUTA, null).estado()).isEqualTo(401);
    assertThat(obtener(RUTA + "?estado=ACTIVA&buscar=apellido" + estudiante + "&idPeriodo=" + periodo, coordinador).cuerpo().get("total").asInt()).isEqualTo(1);
    assertThat(obtener(RUTA + "?estado=FINALIZADA", coordinador).cuerpo().get("total").asInt()).isZero();
  }

  private Map<String, Object> designacion(int postulacion) {
    return new HashMap<>(Map.of("idPostulacion", postulacion, "idModalidad", version, "horasSemanales", 6.5, "idDocente", docente, "fechaInicio", HOY.toString()));
  }

  private List<Integer> aLaVez(int... postulaciones) {
    var pedidos = Stream.of(postulaciones[0], postulaciones[1]).map(p -> CompletableFuture.supplyAsync(() -> enviar(RUTA, coordinador, designacion(p)).estado())).toList();
    return pedidos.stream().map(CompletableFuture::join).toList();
  }
}
