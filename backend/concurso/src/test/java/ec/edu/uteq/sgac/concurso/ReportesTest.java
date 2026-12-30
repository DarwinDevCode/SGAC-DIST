package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-46 y CU-47: cuadro de resultados e historial del estudiante (RF-041, RF-042). */
class ReportesTest extends PruebaDeSeleccion {
  private static final String HISTORIAL = "/api/v1/historial";
  private final String decano = LlavesDePrueba.token(persona("DECANO", null), "DECANO", c -> c.claim("unidad", 1));

  @Test
  @DisplayName("El reporte trae los mismos puntajes que el orden de mérito y solo lo ven la carrera y la facultad")
  void resultados() throws Exception {
    String ruta = "/api/v1/convocatorias/" + convocatoria + "/resultados/reporte";
    assertThat(obtener(ruta, coordinador).estado()).as("nada cerrado").isEqualTo(409);
    var cierre = concursoCerrado();
    var r = obtener(ruta, coordinador);
    assertThat(r.estado()).isEqualTo(200);
    assertThat(r.original().getContentType()).isEqualTo("application/pdf");
    String texto;
    try (var d = Loader.loadPDF(r.original().getContentAsByteArray())) {
      texto = new PDFTextStripper().getText(d);
    }
    assertThat(texto).contains("Facultad de prueba", "Carrera " + carrera, "Cupos: 1", "Ganador", "No ganador");
    cierre.get("puestos").forEach(p -> {
      assertThat(texto).contains(p.get("estudiante").asString());
      p.get("puntajes").forEach(x -> assertThat(texto).contains(x.get("puntaje").decimalValue().setScale(2).toPlainString().replace('.', ',')));
    });
    assertThat(obtener(ruta, decano).estado()).isEqualTo(200);
    assertThat(obtener(ruta, coordinador(carrera())).estado()).as("otra carrera").isEqualTo(404);
    assertThat(obtener(ruta, LlavesDePrueba.token(persona("DECANO", null), "DECANO", c -> c.claim("unidad", 999))).estado()).as("otra facultad").isEqualTo(404);
    assertThat(obtener(ruta, comision.getFirst()).estado()).isEqualTo(403);
  }

  @Test
  @DisplayName("El historial reúne postulaciones y resultados, y el resultado aparece al publicarlo")
  void historial() {
    unaAsignatura();
    var cierre = concursoCerrado();
    int gana = PROPIETARIO.sql("SELECT id_estudiante FROM seleccion.postulacion WHERE id_oferta = :o AND estado = 'GANADORA'").param("o", oferta).query(Integer.class).single();
    var antes = obtener(HISTORIAL + "/" + gana, coordinador).cuerpo();
    assertThat(antes.get("hechos").valueStream().map(h -> h.get("tipo").asString())).containsExactly("POSTULACION");
    var publicacion = enviar("/api/v1/convocatorias/" + convocatoria + "/resultados", coordinador, Map.of("resolucion", Map.of("organo", "Consejo Directivo", "numero", "P-" + convocatoria, "fecha", HOY.toString())));
    assertThat(publicacion.estado()).as(publicacion.cuerpo().toString()).isEqualTo(200);
    var hechos = obtener(HISTORIAL + "/" + gana, decano).cuerpo().get("hechos");
    assertThat(hechos.valueStream().map(h -> h.get("tipo").asString())).containsExactly("RESULTADO", "POSTULACION");
    assertThat(hechos.get(0).get("detalle").asString()).isEqualTo("Puesto 1, " + cierre.get("puestos").get(0).get("total").decimalValue().setScale(2).toPlainString().replace('.', ',') + " puntos");

    assertThat(obtener(HISTORIAL + "/" + gana, coordinador(carrera())).estado()).as("otra carrera").isEqualTo(404);
    assertThat(obtener(HISTORIAL + "/" + gana, comision.getFirst()).estado()).isEqualTo(403);
    var pagina = obtener(HISTORIAL + "?tamano=1", coordinador).cuerpo();
    assertThat(pagina.get("total").asInt()).isEqualTo(2);
    assertThat(pagina.get("contenido")).hasSize(1);
    var busqueda = obtener(HISTORIAL + "?texto=NOMBRE" + gana + " apellido", coordinador).cuerpo().get("contenido");
    assertThat(busqueda).hasSize(1);
    assertThat(busqueda.get(0).get("id").asInt()).isEqualTo(gana);
  }

  @Test
  @DisplayName("El Decano consulta las convocatorias publicadas de su facultad, sin los borradores")
  void convocatoriasDeLaFacultad() {
    assertThat(obtener("/api/v1/convocatorias/" + convocatoria, decano).estado()).isEqualTo(200);
    assertThat(obtener("/api/v1/convocatorias", decano).cuerpo().valueStream().map(c -> c.get("etapa").asString())).isNotEmpty().doesNotContain("BORRADOR");
    assertThat(enviar("/api/v1/convocatorias/" + convocatoria + "/anulacion", decano, Map.of("motivo", "x")).estado()).isEqualTo(403);
  }

  /** Un ganador y otro con menos puntaje. */
  private tools.jackson.databind.JsonNode concursoCerrado() {
    forzar("UPDATE seleccion.oferta SET cupos = 1 WHERE id_oferta = " + oferta);
    int gana = admitida();
    int sigue = admitida();
    calificar(gana, "9.6", "10", "4", "5");
    calificar(sigue, "8", "9.5", "3.5", "4");
    terminarInscripcion();
    var r = cerrar(List.of(gana, sigue), List.of());
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    return r.cuerpo();
  }
}
