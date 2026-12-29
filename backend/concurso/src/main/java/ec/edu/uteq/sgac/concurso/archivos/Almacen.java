package ec.edu.uteq.sgac.concurso.archivos;

import java.io.InputStream;

/** Lugar donde se guarda el contenido de los archivos. Cambiarlo no afecta al resto del servicio (ADR-007). */
interface Almacen {
  void guardar(String clave, byte[] contenido);

  InputStream leer(String clave);

  void eliminar(String clave);
}
