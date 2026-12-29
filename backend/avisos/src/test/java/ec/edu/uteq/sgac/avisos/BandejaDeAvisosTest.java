package ec.edu.uteq.sgac.avisos;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.comun.pruebas.Infraestructura;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** CU-02: consultar los avisos (RF-018, RNF-004). */
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.retry.initial-interval=50ms")
@AutoConfigureMockMvc
@Import(Infraestructura.class)
class BandejaDeAvisosTest {
  private static final String RUTA = "/api/v1/avisos";
  private static final int UNO = 901;
  private static final int OTRO = 902;

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired JsonMapper json;

  private record Respuesta(int estado, JsonNode cuerpo) {}

  @BeforeEach
  void avisos() {
    jdbc.sql("DELETE FROM soporte.aviso WHERE id_usuario IN (901, 902)").update();
    for (int u : List.of(UNO, OTRO)) {
      jdbc.sql("INSERT INTO seguridad.usuario VALUES (:id, 'Ana', 'Vera', 'a@uteq.edu.ec', 'ACTIVO', 1) ON CONFLICT DO NOTHING").param("id", u).update();
      for (int i = 1; i <= 3; i++) {
        jdbc.sql("INSERT INTO soporte.aviso (id_evento, id_usuario, titulo, mensaje, enlace, creado_en) VALUES (:e, :u, :t, 'Mensaje', '/estudiante/postulaciones/1', now() - make_interval(mins => :m))")
            .param("e", UUID.randomUUID()).param("u", u).param("t", "Aviso " + i).param("m", 10 - i).update();
      }
    }
  }

  @Test
  @DisplayName("Cada persona ve solo sus avisos, del más reciente al más antiguo y por páginas")
  void listar() {
    var p = pedir(HttpMethod.GET, "?tamano=2", UNO).cuerpo();
    assertThat(p.get("total").asInt()).isEqualTo(3);
    assertThat(p.get("contenido").valueStream().map(a -> a.get("titulo").asString())).containsExactly("Aviso 3", "Aviso 2");
    assertThat(p.get("contenido").get(0).get("enlace").asString()).isEqualTo("/estudiante/postulaciones/1");
    assertThat(sinLeer(UNO)).isEqualTo(3);
    assertThat(pedir(HttpMethod.GET, "", null).estado()).isEqualTo(401);
  }

  @Test
  @DisplayName("Marca como leído un aviso propio y conserva la primera lectura; uno ajeno no existe")
  void leer() {
    long id = primero(UNO);
    assertThat(pedir(HttpMethod.PUT, "/" + id + "/lectura", OTRO).estado()).isEqualTo(404);
    assertThat(sinLeer(UNO)).isEqualTo(3);
    assertThat(pedir(HttpMethod.PUT, "/" + id + "/lectura", UNO).estado()).isEqualTo(204);
    String antes = leidoEn(id);
    pedir(HttpMethod.PUT, "/" + id + "/lectura", UNO);
    assertThat(leidoEn(id)).isEqualTo(antes);
    assertThat(pedir(HttpMethod.GET, "?soloSinLeer=true", UNO).cuerpo().get("total").asInt()).isEqualTo(2);
  }

  @Test
  @DisplayName("Marcar todos no alcanza al que llegó después ni a los de otra persona")
  void leerTodos() {
    long visto = jdbc.sql("SELECT max(id_aviso) FROM soporte.aviso WHERE id_usuario = 901").query(Long.class).single();
    jdbc.sql("INSERT INTO soporte.aviso (id_usuario, titulo, mensaje) VALUES (901, 'Nuevo', 'Mensaje')").update();
    assertThat(pedir(HttpMethod.PUT, "/lectura?hasta=" + visto, UNO).estado()).isEqualTo(204);
    assertThat(sinLeer(UNO)).isOne();
    assertThat(sinLeer(OTRO)).isEqualTo(3);
  }

  @Test
  @DisplayName("La API coincide con el contrato que usa el frontend")
  void contrato() throws Exception {
    Contratos.comprobarApi("avisos.openapi.json", mvc.perform(MockMvcRequestBuilders.get("/v3/api-docs")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
  }

  private int sinLeer(int usuario) {
    return pedir(HttpMethod.GET, "/sin-leer", usuario).cuerpo().get("cantidad").asInt();
  }

  private long primero(int usuario) {
    return pedir(HttpMethod.GET, "", usuario).cuerpo().get("contenido").get(0).get("id").asLong();
  }

  private String leidoEn(long id) {
    return jdbc.sql("SELECT leido_en::text FROM soporte.aviso WHERE id_aviso = :id").param("id", id).query(String.class).single();
  }

  private Respuesta pedir(HttpMethod metodo, String ruta, Integer usuario) {
    try {
      var s = MockMvcRequestBuilders.request(metodo, RUTA + ruta);
      if (usuario != null) s.header("Authorization", "Bearer " + LlavesDePrueba.token(usuario, "ESTUDIANTE"));
      var r = mvc.perform(s).andReturn().getResponse();
      String texto = r.getContentAsString(StandardCharsets.UTF_8);
      return new Respuesta(r.getStatus(), json.readTree(texto.isEmpty() ? "{}" : texto));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
