package ec.edu.uteq.sgac.comun.datos;

import java.util.List;

/** Una página de resultados. La numeración empieza en 0. */
public record Pagina<T>(List<T> contenido, int pagina, int tamano, long total) {
  private static final int TAMANO_MAXIMO = 100;

  public static int tamanoValido(int pedido) {
    return Math.clamp(pedido, 1, TAMANO_MAXIMO);
  }
}
