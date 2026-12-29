package ec.edu.uteq.sgac.concurso.convocatorias;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Lo que el coordinador escribe en una convocatoria. En un borrador pueden faltar las fechas y las asignaturas.
 *
 * @param revision la que se leyó: si alguien guardó después, el cambio se rechaza
 */
@Schema(name = "EdicionConvocatoria")
public record EdicionConvocatoria(@Schema(nullable = true) ConsultaConvocatorias.Tipo tipo, @Schema(nullable = true) Integer idPeriodo,
    @Schema(nullable = true) LocalDate inscripcionDesde, @Schema(nullable = true) LocalDate inscripcionHasta, @Schema(nullable = true) LocalDate oposicionPrevista,
    List<Oferta> ofertas, List<Actividad> calendario, int revision) {

  @Schema(name = "EdicionOferta")
  public record Oferta(@Schema(nullable = true) Integer idAsignatura, @Schema(nullable = true) Integer idModalidad,
      @Schema(nullable = true) BigDecimal horasSemanales, @Schema(nullable = true) Integer cupos) {}

  @Schema(name = "EdicionActividad")
  public record Actividad(String nombre, @Schema(nullable = true) LocalDate fecha) {}

  public EdicionConvocatoria {
    ofertas = ofertas == null ? List.of() : List.copyOf(ofertas);
    calendario = calendario == null ? List.of() : List.copyOf(calendario);
  }
}
