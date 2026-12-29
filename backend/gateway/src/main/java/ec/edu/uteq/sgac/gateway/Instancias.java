package ec.edu.uteq.sgac.gateway;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Instancias de un servicio. Docker entrega una dirección por cada contenedor en marcha: al agregar o quitar uno no hay que cambiar la
 * configuración. Se prefiere la que tiene menos solicitudes en curso, porque repartirlas por igual las acumula en la más lenta (una
 * recién iniciada, por ejemplo). La que acaba de fallar pasa al final durante unos segundos.
 */
class Instancias {
  private static final Duration DESCANSO = Duration.ofSeconds(10);

  private final List<URI> direcciones;
  private final AtomicInteger turno = new AtomicInteger();
  private final Map<URI, Instant> conFallas = new ConcurrentHashMap<>();
  private final Map<URI, Integer> enCurso = new ConcurrentHashMap<>();

  Instancias(List<URI> direcciones) {
    this.direcciones = direcciones;
  }

  /** En el orden en que conviene intentarlas. */
  List<URI> enOrden() {
    var todas = new ArrayList<URI>();
    direcciones.forEach(d -> todas.addAll(resolver(d)));
    Collections.sort(todas);
    Collections.rotate(todas, -Math.floorMod(turno.getAndIncrement(), todas.size()));
    conFallas.values().removeIf(hasta -> hasta.isBefore(Instant.now()));
    // Con la misma carga se conserva el turno. La copia evita que los valores cambien mientras se ordena
    var carga = Map.copyOf(enCurso);
    todas.sort(Comparator.<URI, Boolean>comparing(conFallas::containsKey).thenComparing(i -> carga.getOrDefault(i, 0)));
    return todas;
  }

  void empieza(URI instancia) {
    enCurso.merge(instancia, 1, Integer::sum);
  }

  void termina(URI instancia) {
    enCurso.computeIfPresent(instancia, (i, n) -> n == 1 ? null : n - 1);
  }

  void fallo(URI instancia) {
    conFallas.put(instancia, Instant.now().plus(DESCANSO));
  }

  private static List<URI> resolver(URI direccion) {
    try {
      var uris = new ArrayList<URI>();
      for (InetAddress ip : InetAddress.getAllByName(direccion.getHost())) {
        String host = ip.getHostAddress();
        uris.add(UriComponentsBuilder.fromUri(direccion).host(host.contains(":") ? "[" + host + "]" : host).build(true).toUri());
      }
      return uris;
    } catch (UnknownHostException e) {
      // Ninguna en marcha: el intento falla con la dirección original y la persona recibe el mensaje de servicio no disponible
      return List.of(direccion);
    }
  }
}
