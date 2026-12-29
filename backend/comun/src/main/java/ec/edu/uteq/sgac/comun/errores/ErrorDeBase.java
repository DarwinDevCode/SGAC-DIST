package ec.edu.uteq.sgac.comun.errores;

import java.util.Optional;
import java.util.regex.Pattern;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataAccessException;

/**
 * Error que PostgreSQL devuelve por una restricción o por un disparador del modelo.
 *
 * @param restriccion nombre de la restricción incumplida, o nulo si lo generó un disparador
 */
public record ErrorDeBase(String restriccion, String mensaje) {
  private static final String UNICIDAD = "23505";
  private static final String REFERENCIA = "23503";
  private static final String EXCLUSION = "23P01";
  private static final String COMPROBACION = "23514";
  /** Los disparadores empiezan su mensaje con el identificador de la regla o del requisito. */
  private static final Pattern REGLA = Pattern.compile("^R(F|N|NF)-\\d+: .+", Pattern.DOTALL);

  public static Optional<ErrorDeBase> de(DataAccessException e) {
    if (!(e.getMostSpecificCause() instanceof PSQLException p) || p.getServerErrorMessage() == null) return Optional.empty();
    var s = p.getServerErrorMessage();
    String restriccion = s.getConstraint();
    return switch (String.valueOf(p.getSQLState())) {
      case UNICIDAD, EXCLUSION -> Optional.of(new ErrorDeBase(restriccion, "Ya existe un registro con esos datos."));
      case REFERENCIA -> Optional.of(new ErrorDeBase(restriccion, "El registro está relacionado con otros datos o ya no existe."));
      case COMPROBACION -> Optional.of(new ErrorDeBase(restriccion,
          s.getMessage() != null && REGLA.matcher(s.getMessage()).matches() ? s.getMessage() : "Los datos no cumplen una regla del sistema."));
      default -> Optional.empty();
    };
  }
}
