package ec.edu.uteq.sgac.concurso.normativa;

import ec.edu.uteq.sgac.comun.errores.Errores;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

/**
 * Comprueba lo que hace falta para guardar un borrador: que cada dato esté completo y no se repita. Lo que depende de varios datos a la vez, como que los
 * rubros no superen a su componente, no impide guardar: lo comprueba la base y se informa como pendiente para activar (RN-26).
 */
@Component
class ValidacionDelReglamento {
  private static final String REPETIDO = "Está repetido.";
  private static final int ENTERO_MAXIMO = 999;

  private final DataSize archivoMaximo;

  ValidacionDelReglamento(@Value("${spring.servlet.multipart.max-file-size}") DataSize archivoMaximo) {
    this.archivoMaximo = archivoMaximo;
  }

  void comprobar(Contenido c) {
    var e = new Errores();
    condiciones(e, c);
    requisitos(e, c.requisitos());
    documentos(e, c);
    componentes(e, c.componentes());
    desempate(e, c);
    modalidades(e, c.modalidades());
    cargos(e, c.cargos());
    causales(e, c.causales());
    e.lanzar();
  }

  private static void condiciones(Errores e, Contenido c) {
    nombre(e, c.nombre());
    decimal(e, c.puntajeMinimo(), "puntajeMinimo", false);
    entero(e, c.maxPostulaciones(), 1, "maxPostulaciones");
    entero(e, c.maxAyudantias(), 1, "maxAyudantias");
    entero(e, c.quorum(), 1, "quorum");
    entero(e, c.diasInscripcion(), 1, "diasInscripcion");
    entero(e, c.diasCitacion(), 0, "diasCitacion");
    entero(e, c.minutosExposicion(), 1, "minutosExposicion");
    entero(e, c.minutosPreguntas(), 0, "minutosPreguntas");
    entero(e, c.umbral(), 0, "umbral");
    if (c.mesesInhabilitacion() != null) entero(e, c.mesesInhabilitacion(), 1, "mesesInhabilitacion");
    e.si(c.periodicidad() == null, "periodicidad", "Elige cada cuánto se informa.");
  }

  static void nombre(Errores e, String nombre) {
    e.texto(nombre, 150, "nombre", "Escribe el nombre del reglamento o de la reforma.");
  }

  private static void requisitos(Errores e, List<Contenido.Requisito> requisitos) {
    Set<String> literales = new HashSet<>();
    for (int i = 0; i < requisitos.size(); i++) {
      var r = requisitos.get(i);
      String fila = "requisitos[" + i + "].";
      e.texto(r.literal(), 5, fila + "literal", "Escribe el literal.").si(!literales.add(r.literal()), fila + "literal", REPETIDO)
          .texto(r.descripcion(), 400, fila + "descripcion", "Describe el requisito.").texto(r.articulo(), 30, fila + "articulo", "Indica el artículo.");
    }
  }

  private void documentos(Errores e, Contenido c) {
    Set<String> literales = c.requisitos().stream().map(Contenido.Requisito::literal).collect(Collectors.toSet());
    Set<String> nombres = new HashSet<>();
    long maximo = archivoMaximo.toKilobytes();
    for (int i = 0; i < c.documentos().size(); i++) {
      var d = c.documentos().get(i);
      String fila = "documentos[" + i + "].";
      e.texto(d.nombre(), 120, fila + "nombre", "Escribe el nombre.").si(!nombres.add(igual(d.nombre())), fila + "nombre", REPETIDO)
          .si(d.tamanoMaximoKb() == null || d.tamanoMaximoKb() < 1 || d.tamanoMaximoKb() > maximo, fila + "tamanoMaximoKb", "Indica un tamaño de hasta " + archivoMaximo.toMegabytes() + " MB.")
          .si(!literales.containsAll(d.respalda()), fila + "respalda", "Respalda un requisito que ya no está.");
    }
  }

  private static void componentes(Errores e, List<Contenido.Componente> componentes) {
    Set<String> nombres = new HashSet<>();
    for (int i = 0; i < componentes.size(); i++) {
      var c = componentes.get(i);
      String fila = "componentes[" + i + "].";
      e.texto(c.nombre(), 60, fila + "nombre", "Escribe el nombre.").si(!nombres.add(igual(c.nombre())), fila + "nombre", REPETIDO)
          .si(c.modo() == null, fila + "modo", "Elige cómo se califica.");
      decimal(e, c.puntajeMaximo(), fila + "puntajeMaximo", true);
      rubros(e, c.rubros(), fila);
    }
  }

  private static void rubros(Errores e, List<Contenido.Rubro> rubros, String componente) {
    Set<String> literales = new HashSet<>();
    for (int i = 0; i < rubros.size(); i++) {
      var r = rubros.get(i);
      String fila = componente + "rubros[" + i + "].";
      e.texto(r.literal(), 5, fila + "literal", "Escribe el literal.").si(!literales.add(r.literal()), fila + "literal", REPETIDO)
          .texto(r.nombre(), 200, fila + "nombre", "Escribe el nombre.").si(r.calculo() == null, fila + "calculo", "Elige cómo se calcula.");
      decimal(e, r.puntajeMaximo(), fila + "puntajeMaximo", true);
      if (r.calculo() == Contenido.Calculo.POR_UNIDAD) decimal(e, r.puntosPorUnidad(), fila + "puntosPorUnidad", true);
      else e.si(r.puntosPorUnidad() != null, fila + "puntosPorUnidad", "Solo se usa si se califica por unidad.");
      if (r.ventanaMeses() != null) entero(e, r.ventanaMeses(), 1, fila + "ventanaMeses");
      e.si(!r.porRangos() && !r.rangos().isEmpty(), fila + "rangos", "Este cálculo no usa una tabla de rangos.");
      rangos(e, r.rangos(), fila);
    }
  }

  private static void rangos(Errores e, List<Contenido.Rango> rangos, String rubro) {
    boolean completos = true;
    for (int i = 0; i < rangos.size(); i++) {
      var g = rangos.get(i);
      String fila = rubro + "rangos[" + i + "].";
      decimal(e, g.desde(), fila + "desde", false);
      decimal(e, g.hasta(), fila + "hasta", false);
      decimal(e, g.puntos(), fila + "puntos", false);
      completos &= g.desde() != null && g.hasta() != null;
      e.si(g.desde() != null && g.hasta() != null && g.hasta().compareTo(g.desde()) < 0, fila + "hasta", "Debe ser mayor o igual que el inicio.");
    }
    if (!completos) return;
    var ordenados = rangos.stream().sorted(Comparator.comparing(Contenido.Rango::desde)).toList();
    for (int i = 1; i < ordenados.size(); i++) {
      e.si(ordenados.get(i).desde().compareTo(ordenados.get(i - 1).hasta()) <= 0, rubro + "rangos[" + rangos.indexOf(ordenados.get(i)) + "].desde", "Se cruza con otro rango.");
    }
  }

  private static void desempate(Errores e, Contenido c) {
    Set<String> componentes = c.componentes().stream().map(Contenido.Componente::nombre).collect(Collectors.toSet());
    for (int i = 0; i < c.desempate().size(); i++) {
      var d = c.desempate().get(i);
      String fila = "desempate[" + i + "].";
      e.texto(d.descripcion(), 200, fila + "descripcion", "Describe el criterio.").si(d.componente() != null && !componentes.contains(d.componente()), fila + "componente", "Elige un componente de esta versión.");
    }
  }

  private static void modalidades(Errores e, List<Contenido.Modalidad> modalidades) {
    Set<String> nombres = new HashSet<>();
    for (int i = 0; i < modalidades.size(); i++) {
      var m = modalidades.get(i);
      String fila = "modalidades[" + i + "].";
      e.texto(m.nombre(), 60, fila + "nombre", "Escribe el nombre.").si(!nombres.add(igual(m.nombre())), fila + "nombre", REPETIDO)
          .si(!horas(m.horasMin(), false), fila + "horasMin", "Indica las horas, con un decimal como máximo.")
          .si(!horas(m.horasMax(), true), fila + "horasMax", "Indica las horas, con un decimal como máximo.")
          .si(m.horasMin() != null && m.horasMax() != null && m.horasMax().compareTo(m.horasMin()) < 0, fila + "horasMax", "Debe ser mayor o igual que el mínimo.");
    }
  }

  private static boolean horas(BigDecimal n, boolean positivo) {
    return n != null && n.signum() >= (positivo ? 1 : 0) && n.compareTo(BigDecimal.valueOf(168)) <= 0 && n.stripTrailingZeros().scale() <= 1;
  }

  private static void cargos(Errores e, List<Contenido.Cargo> cargos) {
    Set<String> nombres = new HashSet<>();
    for (int i = 0; i < cargos.size(); i++) {
      var g = cargos.get(i);
      String fila = "cargos[" + i + "].";
      e.texto(g.nombre(), 40, fila + "nombre", "Escribe el cargo.").si(!nombres.add(igual(g.nombre())), fila + "nombre", REPETIDO)
          .texto(g.descripcion(), 200, fila + "descripcion", "Indica quién lo ocupa.");
      entero(e, g.cantidad(), 1, fila + "cantidad");
    }
  }

  private static void causales(Errores e, List<Contenido.Causal> causales) {
    Set<String> vistas = new HashSet<>();
    for (int i = 0; i < causales.size(); i++) {
      var c = causales.get(i);
      String fila = "causales[" + i + "].";
      e.si(c.tipo() == null, fila + "tipo", "Elige el tipo.").texto(c.descripcion(), 200, fila + "descripcion", "Describe la causal.")
          .si(!vistas.add(igual(c.descripcion())), fila + "descripcion", REPETIDO)
          .si(c.articulo() != null && c.articulo().length() > 30, fila + "articulo", "Usa como máximo 30 caracteres.");
    }
  }

  private static void entero(Errores e, Integer n, int minimo, String campo) {
    e.si(n == null || n < minimo || n > ENTERO_MAXIMO, campo, "Indica un número entre " + minimo + " y " + ENTERO_MAXIMO + ".");
  }

  private static void decimal(Errores e, BigDecimal n, String campo, boolean positivo) {
    e.si(n == null || n.signum() < 0 || positivo && n.signum() == 0 || n.compareTo(BigDecimal.valueOf(999)) > 0, campo, positivo ? "Indica un número mayor que cero." : "Indica un número desde cero.")
        .si(n != null && n.scale() > 2, campo, "Usa como máximo dos decimales.");
  }

  private static String igual(String texto) {
    return texto.toLowerCase(Locale.ROOT);
  }
}
