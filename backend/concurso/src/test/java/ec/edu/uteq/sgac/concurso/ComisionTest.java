package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-23: registrar la comisión y reemplazar a un integrante (RF-020, RF-060). */
class ComisionTest extends PruebaDePostulaciones {
  private String ruta;
  private List<Integer> cargos;

  @BeforeEach
  void ruta() {
    ruta = "/api/v1/convocatorias/" + convocatoria + "/comision";
    cargos = obtener(ruta, coordinador).cuerpo().get("cargos").valueStream().map(c -> c.get("id").asInt()).toList();
  }

  @Test
  @DisplayName("La composición sale del reglamento: incompleta se guarda y dice qué falta; completa, ya no falta nada")
  void registro() {
    assertThat(cargos).hasSize(3);
    var r = cambiar(ruta, coordinador, comision(docente())).cuerpo();
    assertThat(r.get("integrantes").size()).isEqualTo(1);
    assertThat(r.get("faltantes").size()).isEqualTo(2);
    assertThat(r.get("faltantes").get(0).asString()).startsWith("La comisión tiene 0 de 1");
    int primero = r.get("integrantes").get(0).get("idUsuario").asInt();
    r = cambiar(ruta, coordinador, comision(primero, docente(), docente())).cuerpo();
    assertThat(r.get("faltantes").isEmpty()).isTrue();
    assertThat(r.get("corregible").asBoolean()).isTrue();
    assertThat(r.get("resolucion").get("numero").asString()).isEqualTo("R-" + convocatoria);
  }

  @Test
  @DisplayName("Rechaza a quien no es de la facultad, a la misma persona dos veces, un cargo de más y una resolución sin datos")
  void rechazos() {
    int d = docente();
    var repetida = cambiar(ruta, coordinador, comision(d, d));
    assertThat(repetida.error("integrantes[1]")).contains("ya está en otro cargo");
    assertThat(cambiar(ruta, coordinador, comision(estudiante)).error("integrantes[0]")).contains("un docente de la facultad");
    var dosEnUno = Map.of("resolucion", resolucion("R", HOY.toString()), "integrantes",
        List.of(Map.of("idCargo", cargos.getFirst(), "idUsuario", d), Map.of("idCargo", cargos.getFirst(), "idUsuario", docente())));
    assertThat(cambiar(ruta, coordinador, dosEnUno).error("integrantes[0]")).contains("más personas");
    var sinResolucion = cambiar(ruta, coordinador, Map.of("integrantes", List.of()));
    assertThat(sinResolucion.error("resolucion.numero")).isNotEmpty();
    assertThat(sinResolucion.error("resolucion.fecha")).isNotEmpty();
    assertThat(sinResolucion.error("integrantes")).isNotEmpty();
    assertThat(cambiar(ruta, coordinador, con(comision(d), "resolucion", resolucion("R", HOY.plusDays(1).toString()))).error("resolucion.fecha")).contains("futura");
  }

  @Test
  @DisplayName("La fecha de la resolución se corrige si nadie más la usa; con otra comisión de por medio, no")
  void resolucionCompartida() {
    int d = docente();
    String numero = "R-" + convocatoria;
    cambiar(ruta, coordinador, comision(d));
    var corregida = cambiar(ruta, coordinador, con(comision(d), "resolucion", resolucion(numero, HOY.minusDays(3).toString()))).cuerpo();
    assertThat(corregida.get("resolucion").get("fecha").asString()).isEqualTo(HOY.minusDays(3).toString());
    int periodo = periodo();
    int otra = asignatura(carrera);
    responsable(otra, periodo, d);
    String rutaOtra = "/api/v1/convocatorias/" + publicada(coordinador, periodo, otra).get("id").asInt() + "/comision";
    assertThat(cambiar(rutaOtra, coordinador, con(comision(d), "resolucion", resolucion(numero, HOY.minusDays(3).toString()))).estado()).isEqualTo(200);
    assertThat(cambiar(rutaOtra, coordinador, con(comision(d), "resolucion", resolucion(numero, HOY.toString()))).error("resolucion.fecha")).contains("otra fecha");
  }

  @Test
  @DisplayName("El reemplazo ocupa el mismo cargo y deja constancia de quién salió, por qué y con qué documento")
  void reemplazo() {
    int sale = docente();
    int entra = docente();
    var c = cambiar(ruta, coordinador, comision(sale, docente(), docente())).cuerpo();
    int integrante = c.get("integrantes").valueStream().filter(i -> i.get("idUsuario").asInt() == sale).findFirst().orElseThrow().get("id").asInt();
    var malo = enviar(ruta + "/reemplazos", coordinador, Map.of("idIntegrante", integrante, "idUsuario", sale));
    assertThat(malo.error("idUsuario")).contains("ya integra");
    assertThat(malo.error("motivo")).isNotEmpty();
    assertThat(malo.error("documento")).isNotEmpty();
    var datos = Map.of("idIntegrante", integrante, "idUsuario", entra, "motivo", "Conflicto de interés", "documento", "Memorando 12");
    var r = enviar(ruta + "/reemplazos", coordinador, datos).cuerpo();
    assertThat(r.get("faltantes").isEmpty()).isTrue();
    assertThat(r.get("integrantes").size()).isEqualTo(4);
    var salio = r.get("integrantes").get(0);
    assertThat(salio.get("idUsuario").asInt()).isEqualTo(sale);
    assertThat(salio.get("hasta").isNull()).isFalse();
    assertThat(salio.get("documentoReemplazo").asString()).isEqualTo("Memorando 12");
    assertThat(r.get("integrantes").get(1).get("idCargo").asInt()).isEqualTo(salio.get("idCargo").asInt());
    assertThat(enviar(ruta + "/reemplazos", coordinador, datos).estado()).as("ya salió").isEqualTo(409);
    assertThat(r.get("corregible").asBoolean()).isFalse();
    assertThat(cambiar(ruta, coordinador, comision(sale)).detalle()).contains("reemplázala");
  }

  @Test
  @DisplayName("Solo la registra el coordinador de la carrera")
  void permisos() {
    assertThat(obtener(ruta, token).estado()).isEqualTo(403);
    assertThat(cambiar(ruta, coordinador(carrera()), comision(docente())).estado()).isEqualTo(404);
    assertThat(enviar("/api/v1/convocatorias/" + convocatoria + "/anulacion", coordinador, Map.of("motivo", "Prueba")).estado()).isEqualTo(200);
    assertThat(cambiar(ruta, coordinador, comision(docente())).detalle()).contains("anulada");
  }

  private Map<String, Object> comision(int... personas) {
    List<Map<String, Object>> integrantes = new ArrayList<>();
    for (int i = 0; i < personas.length; i++) integrantes.add(Map.of("idCargo", cargos.get(i), "idUsuario", personas[i]));
    return Map.of("resolucion", resolucion("R-" + convocatoria, HOY.minusDays(1).toString()), "integrantes", integrantes);
  }

  private static Map<String, Object> resolucion(String numero, String fecha) {
    return Map.of("organo", "Consejo Directivo", "numero", numero, "fecha", fecha);
  }
}
