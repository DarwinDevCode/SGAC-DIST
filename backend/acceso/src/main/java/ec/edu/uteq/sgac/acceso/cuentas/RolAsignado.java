package ec.edu.uteq.sgac.acceso.cuentas;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Rol vigente de una cuenta con su ámbito.
 *
 * @param ambito nombre de la carrera o de la unidad, o nulo si el rol no lo necesita
 */
@Schema(name = "RolAsignado")
public record RolAsignado(
    int idAsignacion,
    String rol,
    String nombreRol,
    @Schema(nullable = true) Integer idUnidad,
    @Schema(nullable = true) Integer idCarrera,
    @Schema(nullable = true) String ambito) {}
