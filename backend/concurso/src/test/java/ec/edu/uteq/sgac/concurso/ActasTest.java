package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** CU-28: acta de la comisión en PDF, en segundo plano (RF-025, RNF-022, RNF-027). */
class ActasTest extends PruebaDeSeleccion {

  @Test
  @DisplayName("El acta trae los mismos puntajes que la pantalla y los nombres y cargos de los integrantes")
  void contenido() throws Exception {
    forzar("UPDATE seleccion.oferta SET cupos = 1 WHERE id_oferta = " + oferta);
    int gana = admitida();
    int sigue = admitida();
    int ausente = admitida();
    calificar(gana, "9.6", "10", "4", "5");
    calificar(sigue, "8", "9.5", "3.5", "4");
    opositar(ausente);
    enviar(SELECCION + "/postulaciones/" + ausente + "/inasistencia", comision.getFirst(), null);
    terminarInscripcion();
    String ruta = SELECCION + "/ofertas/" + oferta + "/acta";
    assertThat(obtener(ruta, comision.getFirst()).detalle()).isEqualTo("El acta se genera al cerrar la calificación.");
    var cierre = cerrar(List.of(gana, sigue), List.of());
    assertThat(cierre.estado()).as(cierre.cuerpo().toString()).isEqualTo(200);
    await().atMost(Duration.ofSeconds(20)).until(() -> actas() == 1);

    String acta = texto(ruta);
    assertThat(acta).contains("Consejo Directivo, resolución C-" + convocatoria, "30,00", "Ganador", "No ganador", "No se presentaron", "Resultado: gana el concurso");
    cierre.cuerpo().get("puestos").forEach(p -> {
      assertThat(acta).contains(p.get("estudiante").asString());
      p.get("puntajes").forEach(x -> assertThat(acta).contains(decimal(x.get("puntaje").decimalValue().setScale(2).toPlainString())));
    });
    personas.forEach(p -> assertThat(acta).contains("Ing. Nombre" + p + " Apellido" + p));
    assertThat(acta).contains("Presidente", "Secretario");
    assertThat(obtener(ruta, coordinador).estado()).as("solo la comisión").isEqualTo(404);
  }

  @Test
  @DisplayName("Generar de nuevo reemplaza el acta; un concurso sin postulantes queda desierto y también la tiene")
  void deNuevo() throws Exception {
    terminarInscripcion();
    String todas = SELECCION + "/convocatorias/" + convocatoria + "/actas";
    assertThat(enviar(todas, comision.getFirst(), null).estado()).as("ninguna asignatura cerrada").isEqualTo(409);
    assertThat(cerrar(List.of(), List.of()).cuerpo().get("estado").asString()).isEqualTo("DESIERTA");
    await().atMost(Duration.ofSeconds(20)).until(() -> actas() == 1);
    assertThat(texto(SELECCION + "/ofertas/" + oferta + "/acta")).contains("se declara desierto").doesNotContain("Orden de mérito");
    int primera = archivo();
    var r = enviar(todas, comision.getFirst(), null);
    assertThat(r.estado()).isEqualTo(202);
    assertThat(r.cuerpo().get("cantidad").asInt()).isEqualTo(1);
    await().atMost(Duration.ofSeconds(20)).until(() -> archivo() != primera);
    assertThat(actas()).isEqualTo(1);
    assertThat(enviar(todas, coordinador, null).estado()).isEqualTo(404);
  }

  private int actas() {
    return PROPIETARIO.sql("SELECT count(*) FROM soporte.archivo WHERE clave LIKE :clave").param("clave", "actas/" + oferta + "/%").query(Integer.class).single();
  }

  private int archivo() {
    return PROPIETARIO.sql("SELECT max(id_archivo) FROM soporte.archivo WHERE clave LIKE :clave").param("clave", "actas/" + oferta + "/%").query(Integer.class).single();
  }

  private String texto(String ruta) throws Exception {
    var r = mvc.perform(MockMvcRequestBuilders.get(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + comision.getFirst())).andReturn().getResponse();
    assertThat(r.getStatus()).isEqualTo(200);
    assertThat(r.getContentType()).isEqualTo("application/pdf");
    return leer(r.getContentAsByteArray());
  }

  private static String leer(byte[] pdf) throws IOException {
    try (var d = Loader.loadPDF(pdf)) {
      return new PDFTextStripper().getText(d);
    }
  }

  private static String decimal(String n) {
    return n.replace('.', ',');
  }
}
