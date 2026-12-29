package ec.edu.uteq.sgac.comun.documentos;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.Text;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * Convierte en PDF una plantilla XHTML guardada como dato (ADR-007, RNF-027).
 *
 * <ul>
 *   <li>{@code {campo}} se reemplaza por su valor, siempre como texto: nada de lo que escribe una persona se interpreta como HTML.
 *   <li>{@code data-cada="lista"} repite el elemento por cada fila; dentro se usan los campos de la fila y los de afuera.
 *   <li>{@code data-si="campo"} quita el elemento si el valor está vacío.
 * </ul>
 */
public final class Plantilla {
  private static final Pattern CAMPO = Pattern.compile("\\{(\\w+)}");

  private Plantilla() {}

  public static byte[] pdf(String xhtml, Map<String, ?> datos) {
    Document documento = leer(xhtml);
    completar(documento.getDocumentElement(), List.of(datos));
    var salida = new ByteArrayOutputStream();
    try {
      // Una plantilla no trae nada de afuera: todo su contenido está en ella
      new PdfRendererBuilder().useFastMode().useUriResolver((base, uri) -> null).withW3cDocument(documento, null).toStream(salida).run();
    } catch (IOException e) {
      throw new IllegalStateException("No se pudo generar el PDF", e);
    }
    return salida.toByteArray();
  }

  private static Document leer(String xhtml) {
    try {
      var fabrica = DocumentBuilderFactory.newInstance();
      fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      return fabrica.newDocumentBuilder().parse(new InputSource(new StringReader(xhtml)));
    } catch (ParserConfigurationException | SAXException | IOException e) {
      throw new IllegalArgumentException("La plantilla no es XHTML válido", e);
    }
  }

  private static void completar(Node nodo, List<Map<String, ?>> ambitos) {
    if (nodo instanceof Text t) {
      t.setData(CAMPO.matcher(t.getData()).replaceAll(m -> Matcher.quoteReplacement(String.valueOf(valor(m.group(1), ambitos)))));
      return;
    }
    if (nodo instanceof Element e) {
      if (e.hasAttribute("data-si")) {
        Object valor = valor(e.getAttribute("data-si"), ambitos);
        if (valor.equals("") || valor.equals(false) || valor instanceof Collection<?> c && c.isEmpty()) {
          e.getParentNode().removeChild(e);
          return;
        }
        e.removeAttribute("data-si");
      }
      if (e.hasAttribute("data-cada")) {
        repetir(e, ambitos);
        return;
      }
    }
    List<Node> hijos = new ArrayList<>();
    for (Node h = nodo.getFirstChild(); h != null; h = h.getNextSibling()) hijos.add(h);
    hijos.forEach(h -> completar(h, ambitos));
  }

  @SuppressWarnings("unchecked")
  private static void repetir(Element e, List<Map<String, ?>> ambitos) {
    var filas = (Collection<Map<String, ?>>) valor(e.getAttribute("data-cada"), ambitos);
    e.removeAttribute("data-cada");
    for (Map<String, ?> fila : filas) {
      Node copia = e.getParentNode().insertBefore(e.cloneNode(true), e);
      List<Map<String, ?>> propios = new ArrayList<>(List.of(fila));
      propios.addAll(ambitos);
      completar(copia, propios);
    }
    e.getParentNode().removeChild(e);
  }

  private static Object valor(String campo, List<Map<String, ?>> ambitos) {
    return ambitos.stream().filter(a -> a.containsKey(campo)).findFirst().map(a -> (Object) a.get(campo))
        .orElseThrow(() -> new IllegalArgumentException("La plantilla usa un campo que no existe: " + campo));
  }
}
