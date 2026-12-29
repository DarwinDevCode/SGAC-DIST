package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Cambio de carrera de una asignatura ofertada (RF-007; B1, diseño de datos, sección 5). */
class CambioDeCarreraTest extends PruebaDeConcurso {
  private int anterior;
  private int nueva;
  private int periodo;
  private int asignatura;
  private String token;

  @BeforeEach
  void datos() {
    anterior = carrera();
    nueva = carrera();
    periodo = periodo();
    asignatura = asignatura(anterior);
    responsable(asignatura, periodo, docente());
    token = coordinador(anterior);
  }

  @Test
  @DisplayName("Acceso sabe si hay ofertas: en un borrador sí, tras quitarla no, y una retirada también cuenta")
  void consultaDeAcceso() {
    String admin = LlavesDePrueba.token(1, "ADMINISTRADOR");
    String ruta = "/interno/asignaturas/" + asignatura + "/ofertas";
    assertThat(obtener(ruta, admin).cuerpo().get("tieneOfertas").asBoolean()).isFalse();
    var b = borradorCompleto(token, periodo, asignatura);
    assertThat(obtener(ruta, admin).cuerpo().get("tieneOfertas").asBoolean()).isTrue();
    assertThat(pedir(HttpMethod.DELETE, "/api/v1/convocatorias/" + b.get("id").asInt(), token, null).estado()).isEqualTo(204);
    assertThat(obtener(ruta, admin).cuerpo().get("tieneOfertas").asBoolean()).isFalse();

    retirar(publicada(token, periodo, asignatura));
    assertThat(obtener(ruta, admin).cuerpo().get("tieneOfertas").asBoolean()).isTrue();
    assertThat(obtener(ruta, token).estado()).isEqualTo(403);
  }

  @Test
  @DisplayName("Si el cambio llega después de la oferta, avisa una vez a los administradores activos y no toca la oferta")
  void ofertaConCarreraAnterior() {
    int activo = persona("ADMINISTRADOR", null);
    int inactivo = persona("ADMINISTRADOR", null);
    PROPIETARIO.sql("UPDATE seguridad.usuario SET estado = 'INACTIVO' WHERE id_usuario = :id").param("id", inactivo).update();
    var b = borradorCompleto(token, periodo, asignatura);
    String antes = ofertaDe(b);

    UUID evento = cambiarCarrera(nueva, 50);
    enviarEvento(evento, Topologia.CATALOGO_ACTUALIZADO, 50, datosDelCambio(nueva));
    cambiarCarrera(nueva, 51);
    cambiarCarrera(anterior, 40);
    testigo();

    List<JsonNode> avisos = avisos();
    assertThat(avisos).as("ni la repetición, ni la misma carrera, ni un cambio atrasado crean otro").hasSize(1);
    JsonNode datos = avisos.getFirst();
    Contratos.comprobarEvento("eventos/oferta.carrera-anterior.v1.json", conSobre(datos));
    assertThat(datos.get("carreraAnterior").asString()).isEqualTo("Carrera " + anterior);
    assertThat(datos.get("convocatoria").asString()).isEqualTo(b.get("nombre").asString());
    List<Integer> destinatarios = new ArrayList<>();
    datos.get("destinatarios").forEach(d -> destinatarios.add(d.asInt()));
    assertThat(destinatarios).contains(activo).doesNotContain(inactivo).doesNotHaveDuplicates();
    assertThat(ofertaDe(b)).as("la oferta sigue igual").isEqualTo(antes);
  }

  @Test
  @DisplayName("También avisa si la oferta está retirada, y no avisa si la asignatura no tiene ofertas")
  void retiradaYSinOfertas() {
    int libre = asignatura(anterior);
    retirar(publicada(token, periodo, asignatura));
    cambiarCarrera(nueva, 50);
    enviarEvento(UUID.randomUUID(), Topologia.CATALOGO_ACTUALIZADO, 50, json.valueToTree(Map.of("catalogo", "ASIGNATURA", "registro", datosDeAsignatura(libre, nueva, "Libre"))));
    testigo();
    assertThat(avisos()).hasSize(1);
    assertThat(PROPIETARIO.sql("SELECT id_carrera FROM academico.asignatura WHERE id_asignatura = :id").param("id", libre).query(Integer.class).single()).isEqualTo(nueva);
  }

  @Test
  @DisplayName("Si la oferta y el cambio ocurren a la vez, la oferta se rechaza o queda el aviso; nunca ninguna de las dos cosas")
  void simultaneos() {
    for (int i = 0; i < 12; i++) {
      asignatura = asignatura(anterior);
      responsable(asignatura, periodo, docente());
      var oferta = CompletableFuture.supplyAsync(() -> enviar("/api/v1/convocatorias", token, edicion(periodo, asignatura)));
      cambiarCarrera(nueva, 50);
      int estado = oferta.join().estado();
      testigo();
      assertThat(estado).isIn(201, 400);
      assertThat(avisos()).as("oferta con estado " + estado).hasSize(estado == 201 ? 1 : 0);
    }
  }

  private JsonNode datosDelCambio(int carrera) {
    return json.valueToTree(Map.of("catalogo", "ASIGNATURA", "registro", datosDeAsignatura(asignatura, carrera, "Asignatura " + asignatura)));
  }

  private UUID cambiarCarrera(int carrera, long secuencia) {
    UUID id = UUID.randomUUID();
    enviarEvento(id, Topologia.CATALOGO_ACTUALIZADO, secuencia, datosDelCambio(carrera));
    return id;
  }

  private List<JsonNode> avisos() {
    return PROPIETARIO.sql("SELECT datos->>'datos' FROM soporte.evento WHERE tipo = :tipo AND (datos->'datos'->>'idAsignatura')::integer = :id ORDER BY id_evento")
        .param("tipo", Topologia.OFERTA_CARRERA_ANTERIOR).param("id", asignatura).query(String.class).list().stream().map(json::readTree).toList();
  }

  /** El publicador agrega el sobre; aquí se toma el del ejemplo para comparar los datos. */
  private String conSobre(JsonNode datos) {
    var e = (ObjectNode) json.readTree(Contratos.leer("eventos/oferta.carrera-anterior.v1.json"));
    e.set("datos", datos);
    return e.toString();
  }

  private static String ofertaDe(JsonNode convocatoria) {
    return PROPIETARIO.sql("SELECT o::text || c::text FROM seleccion.oferta o JOIN seleccion.convocatoria c USING (id_convocatoria) WHERE id_convocatoria = :id")
        .param("id", convocatoria.get("id").asInt()).query(String.class).single();
  }

  /** El retiro se construye en el incremento 4; aquí se deja la oferta como quedará. */
  private void retirar(JsonNode convocatoria) {
    PROPIETARIO.sql("""
        WITH m AS (INSERT INTO seleccion.modificacion_convocatoria (id_convocatoria, tipo, motivo, id_autor) SELECT :id, 'RETIRO', 'Prueba', id_usuario FROM seguridad.usuario LIMIT 1 RETURNING id_modificacion)
        UPDATE seleccion.oferta o SET estado = 'RETIRADA', id_modificacion_retiro = m.id_modificacion FROM m WHERE o.id_convocatoria = :id""")
        .param("id", convocatoria.get("id").asInt()).update();
  }
}
