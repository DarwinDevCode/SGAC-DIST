package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-25: citar a la oposición (RF-022, RN-07). El reglamento de prueba exige siete días de anticipación. */
class CitacionTest extends PruebaDeSeleccion {

  @Test
  @DisplayName("Se cita después de la inscripción; cada postulante recibe su aviso y ve la citación")
  void citar() {
    int primera = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    forzar("UPDATE seleccion.postulacion SET estado = 'ADMITIDA' WHERE id_postulacion = " + primera);
    int segunda = admitida();
    var citas = List.of(cita(primera, 7, "09:00"), cita(segunda, 7, "09:30"));
    assertThat(citar(citas).detalle()).startsWith("Podrás citar cuando termine la inscripción");
    cerrarInscripcion();
    assertThat(citar(citas).estado()).isEqualTo(204);
    assertThat(eventos(Topologia.OPOSICION_CITADA, primera)).hasSize(1).allSatisfy(d -> assertThat(d.get("destinatarios").get(0).asInt()).isEqualTo(estudiante));

    var propia = obtener(RUTA + "/" + primera, token).cuerpo();
    assertThat(propia.get("citacion").get("lugar").asString()).isEqualTo("Aula 1");
    assertThat(propia.get("puedeDesistir").asBoolean()).isFalse();
    assertThat(propia.get("minutosExposicion").asInt()).isEqualTo(20);

    assertThat(citar(List.of(cita(primera, 9, "11:00"), cita(segunda, 9, "11:30"))).estado()).as("se puede cambiar").isEqualTo(204);
    assertThat(citar(List.of(cita(primera, 9, "11:00"))).estado()).as("sin cambios no se avisa otra vez").isEqualTo(204);
    assertThat(eventos(Topologia.OPOSICION_CITADA, primera)).hasSize(2);
  }

  @Test
  @DisplayName("Rechaza fechas sin la anticipación, fuera del orden de inscripción y a quien no fue admitido")
  void rechazos() {
    int primera = admitida();
    int segunda = admitida();
    int enviada = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    cerrarInscripcion();
    assertThat(citar(List.of(cita(primera, 6, "09:00"))).error("citaciones[0].fechaHora")).startsWith("La primera fecha posible es el");
    assertThat(citar(List.of(cita(primera, 8, "09:00"), cita(segunda, 8, "09:00"))).error("citaciones[1].fechaHora")).contains("orden de inscripción");
    assertThat(citar(List.of(cita(segunda, 8, "09:00"), cita(primera, 8, "10:00"))).error("citaciones[1].fechaHora")).contains("orden de inscripción");
    assertThat(citar(List.of(cita(enviada, 8, "09:00"))).error("citaciones[0].tema")).contains("admitidos");
    var vacia = citar(List.of(Map.of("idPostulacion", primera)));
    assertThat(List.of(vacia.error("citaciones[0].tema"), vacia.error("citaciones[0].lugar"), vacia.error("citaciones[0].fechaHora"))).allMatch(e -> !e.isEmpty());
    assertThat(eventos(Topologia.OPOSICION_CITADA, primera)).isEmpty();
    assertThat(cambiar(SELECCION + "/ofertas/" + oferta + "/citaciones", coordinador, List.of(cita(primera, 8, "09:00"))).estado()).isEqualTo(404);
  }

  @Test
  @DisplayName("Con la oposición calificada ya no se cambia la citación")
  void calificada() {
    int id = admitida();
    cerrarInscripcion();
    opositar(id);
    calificarOposicion(comision.getFirst(), id, "8", "3", "5");
    assertThat(citar(List.of(cita(id, 8, "09:00"))).error("citaciones[0].fechaHora")).contains("ya tiene calificaciones");
  }

  private void cerrarInscripcion() {
    fechas(HOY.minusDays(10).toString(), HOY.minusDays(1).toString());
  }

  private Respuesta citar(List<Map<String, Object>> citas) {
    return cambiar(SELECCION + "/ofertas/" + oferta + "/citaciones", comision.get(1), citas);
  }

  private static Map<String, Object> cita(int id, int dias, String hora) {
    LocalDate dia = HOY.plusDays(dias);
    return Map.of("idPostulacion", id, "tema", "Normalización", "lugar", "Aula 1", "fechaHora", dia + "T" + hora + ":00-05:00");
  }
}
