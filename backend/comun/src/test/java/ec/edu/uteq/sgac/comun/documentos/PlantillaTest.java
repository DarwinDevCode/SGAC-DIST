package ec.edu.uteq.sgac.comun.documentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PlantillaTest {

  @Test
  @DisplayName("Completa campos, repite filas y no interpreta lo que escribió una persona")
  void completa() throws IOException {
    String xhtml = """
        <html><head><style>td { color: black }</style></head><body><h1>Acta de {asignatura}</h1><p data-si="nota">Nota: {nota}</p>
        <table><tr data-cada="filas"><td>{nombre}</td><td data-cada="puntajes">{valor}</td><td>de {asignatura}</td></tr></table></body></html>""";
    String texto = texto(Plantilla.pdf(xhtml, Map.of("asignatura", "Programación & Diseño", "nota", "", "filas", List.of(
        Map.of("nombre", "Núñez <b>Íñigo</b>", "puntajes", List.of(Map.of("valor", "12,50"), Map.of("valor", "$1"))), Map.of("nombre", "{asignatura}", "puntajes", List.of())))));
    assertThat(texto).contains("Acta de Programación & Diseño", "Núñez <b>Íñigo</b>", "12,50", "$1", "{asignatura}").doesNotContain("Nota");
  }

  @Test
  @DisplayName("Rechaza un campo desconocido y una plantilla con entidades externas")
  void rechaza() {
    assertThatIllegalArgumentException().isThrownBy(() -> Plantilla.pdf("<html><body>{otro}</body></html>", Map.of())).withMessageContaining("otro");
    assertThatIllegalArgumentException().isThrownBy(() -> Plantilla.pdf("<!DOCTYPE html [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><html><body>&x;</body></html>", Map.of()));
  }

  private static String texto(byte[] pdf) throws IOException {
    try (var d = Loader.loadPDF(pdf)) {
      return new PDFTextStripper().getText(d);
    }
  }
}
