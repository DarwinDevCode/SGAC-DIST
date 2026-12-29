package ec.edu.uteq.sgac.comun.datos;

import java.sql.SQLException;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;

/** Reconoce los errores que terminan cuando la base vuelve a la normalidad: no responde o solo admite consultas. */
public final class BaseSinCambios {
  static final String SOLO_CONSULTA = "25006";

  private BaseSinCambios() {}

  /** La base principal falló y responde la réplica. */
  public static boolean soloConsulta(Throwable e) {
    return NestedExceptionUtils.getMostSpecificCause(e) instanceof SQLException s && SOLO_CONSULTA.equals(s.getSQLState());
  }

  public static boolean pasajero(Throwable e) {
    // La conexión se cortó a mitad de la operación y tampoco se pudo deshacer
    if (e instanceof TransactionSystemException t && t.getOriginalException() != null) return pasajero(t.getOriginalException());
    return e instanceof CannotCreateTransactionException || e instanceof DataAccessResourceFailureException || soloConsulta(e);
  }
}
