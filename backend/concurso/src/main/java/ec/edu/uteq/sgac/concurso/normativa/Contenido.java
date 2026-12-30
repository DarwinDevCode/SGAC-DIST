package ec.edu.uteq.sgac.concurso.normativa;

import ec.edu.uteq.sgac.comun.archivos.Archivos.Formato;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Lo que dispone una versión del reglamento (RF-051, RF-052, RF-055, RF-056). Los textos y los números se guardan siempre de la misma forma: así dos
 * contenidos iguales lo son también para el programa, que solo escribe las partes que cambiaron.
 *
 * @param umbral incumplimientos que se toleran
 * @param mesesInhabilitacion nulo si quien pierde una ayudantía no puede volver a postular
 */
@Schema(name = "ContenidoDelReglamento")
public record Contenido(String nombre, BigDecimal puntajeMinimo, Integer maxPostulaciones, Integer maxAyudantias, Integer quorum, Integer diasInscripcion, Integer diasCitacion,
    Integer minutosExposicion, Integer minutosPreguntas, Periodicidad periodicidad, Integer umbral, @Schema(nullable = true) Integer mesesInhabilitacion, List<Requisito> requisitos,
    List<Documento> documentos, List<Componente> componentes, List<Criterio> desempate, List<Modalidad> modalidades, List<Cargo> cargos, List<Causal> causales) {

  @Schema(name = "PeriodicidadDeInforme", enumAsRef = true)
  public enum Periodicidad { SEMANAL, QUINCENAL, MENSUAL, SEMESTRAL }

  @Schema(name = "ResponsableDeRequisito", enumAsRef = true)
  public enum Responsable { COORDINADOR, DOCENTE }

  @Schema(name = "ModoDelComponente", enumAsRef = true)
  public enum Modo { UNICA, PROMEDIO }

  @Schema(name = "TipoDeCalculo", enumAsRef = true)
  public enum Calculo { RANGO, RANGO_ACUMULADO, POR_UNIDAD, DIRECTO }

  @Schema(name = "TipoDeCausal", enumAsRef = true)
  public enum TipoDeCausal { PERDIDA, FINALIZACION }

  /** @param responsable puede faltar mientras es borrador */
  @Schema(name = "RequisitoDelReglamento")
  public record Requisito(String literal, String descripcion, String articulo, boolean obligatorio, boolean soloPracticaLaboral, @Schema(nullable = true) Responsable responsable) {
    public Requisito {
      literal = limpio(literal);
      descripcion = limpio(descripcion);
      articulo = limpio(articulo);
    }
  }

  /** @param respalda literales de los requisitos que se comprueban con él */
  @Schema(name = "DocumentoDelReglamento")
  public record Documento(String nombre, boolean obligatorio, Integer tamanoMaximoKb, List<Formato> formatos, List<String> respalda) {
    public Documento {
      nombre = limpio(nombre);
      formatos = lista(formatos).stream().distinct().sorted().toList();
      respalda = lista(respalda).stream().map(Contenido::limpio).distinct().sorted().toList();
    }
  }

  @Schema(name = "ComponenteDelReglamento")
  public record Componente(String nombre, BigDecimal puntajeMaximo, Modo modo, List<Rubro> rubros) {
    public Componente {
      nombre = limpio(nombre);
      puntajeMaximo = numero(puntajeMaximo);
      rubros = lista(rubros);
    }
  }

  @Schema(name = "RubroDelReglamento")
  public record Rubro(String literal, String nombre, Calculo calculo, BigDecimal puntajeMaximo, @Schema(nullable = true) BigDecimal puntosPorUnidad,
      @Schema(nullable = true) Integer ventanaMeses, List<Rango> rangos) {
    public Rubro {
      literal = limpio(literal);
      nombre = limpio(nombre);
      puntajeMaximo = numero(puntajeMaximo);
      puntosPorUnidad = numero(puntosPorUnidad);
      rangos = lista(rangos);
    }

    boolean porRangos() {
      return calculo == Calculo.RANGO || calculo == Calculo.RANGO_ACUMULADO;
    }
  }

  @Schema(name = "RangoDeNotas")
  public record Rango(BigDecimal desde, BigDecimal hasta, BigDecimal puntos) {
    public Rango {
      desde = numero(desde);
      hasta = numero(hasta);
      puntos = numero(puntos);
    }
  }

  /** @param componente el que decide; nulo si lo aplica la comisión */
  @Schema(name = "CriterioDelReglamento")
  public record Criterio(String descripcion, @Schema(nullable = true) String componente) {
    public Criterio {
      descripcion = limpio(descripcion);
      componente = componente == null || componente.isBlank() ? null : componente.strip();
    }
  }

  @Schema(name = "ModalidadDelReglamento")
  public record Modalidad(String nombre, BigDecimal horasMin, BigDecimal horasMax, boolean practicaLaboral) {
    public Modalidad {
      nombre = limpio(nombre);
      horasMin = numero(horasMin);
      horasMax = numero(horasMax);
    }
  }

  @Schema(name = "CargoDelReglamento")
  public record Cargo(String nombre, String descripcion, Integer cantidad) {
    public Cargo {
      nombre = limpio(nombre);
      descripcion = limpio(descripcion);
    }
  }

  @Schema(name = "CausalDelReglamento")
  public record Causal(TipoDeCausal tipo, String descripcion, @Schema(nullable = true) String articulo) {
    public Causal {
      descripcion = limpio(descripcion);
      articulo = articulo == null || articulo.isBlank() ? null : articulo.strip();
    }
  }

  public Contenido {
    nombre = limpio(nombre);
    puntajeMinimo = numero(puntajeMinimo);
    requisitos = lista(requisitos);
    documentos = lista(documentos);
    componentes = lista(componentes);
    desempate = lista(desempate);
    modalidades = lista(modalidades);
    cargos = lista(cargos);
    causales = lista(causales);
  }

  Contenido conNombre(String otro) {
    return new Contenido(otro, puntajeMinimo, maxPostulaciones, maxAyudantias, quorum, diasInscripcion, diasCitacion, minutosExposicion, minutosPreguntas, periodicidad, umbral, mesesInhabilitacion,
        requisitos, documentos, componentes, desempate, modalidades, cargos, causales);
  }

  /** Lo que se guarda en la propia versión y no en otra tabla. */
  List<Object> condiciones() {
    return Arrays.asList(nombre, puntajeMinimo, maxPostulaciones, maxAyudantias, quorum, diasInscripcion, diasCitacion, minutosExposicion, minutosPreguntas, periodicidad, umbral, mesesInhabilitacion);
  }

  private static String limpio(String texto) {
    return texto == null ? "" : texto.strip();
  }

  /** Con dos decimales. Uno que tenga más se deja como llegó, para rechazarlo en lugar de redondearlo. */
  private static BigDecimal numero(BigDecimal n) {
    return n == null || n.stripTrailingZeros().scale() > 2 ? n : n.setScale(2);
  }

  private static <T> List<T> lista(List<T> valores) {
    return valores == null ? List.of() : valores.stream().filter(Objects::nonNull).toList();
  }
}
