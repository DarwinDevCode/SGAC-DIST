package ec.edu.uteq.sgac.concurso.postulaciones;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/**
 * Lo que declara el estudiante al postular. El sistema no lo consulta en el SGA (RN-19).
 *
 * @param documentos tipo de cada archivo enviado, en el mismo orden que los archivos
 */
@Schema(name = "DatosPostulacion")
public record DatosPostulacion(int idOferta, @Schema(nullable = true) Integer idCarrera, @Schema(nullable = true) Integer semestre,
    @Schema(nullable = true) BigDecimal porcentajeMalla, @Schema(nullable = true) BigDecimal calificacion,
    @Schema(nullable = true) BigDecimal horasDisponibles, boolean practicaLaboral, List<Integer> documentos) {

  public DatosPostulacion {
    documentos = documentos == null ? List.of() : List.copyOf(documentos);
  }
}
