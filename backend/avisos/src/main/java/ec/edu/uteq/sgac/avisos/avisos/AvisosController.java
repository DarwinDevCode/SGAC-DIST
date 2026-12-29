package ec.edu.uteq.sgac.avisos.avisos;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/avisos")
@Tag(name = "Avisos")
class AvisosController {
  @Schema(name = "AvisosSinLeer")
  record SinLeer(int cantidad) {}

  private final BandejaDeAvisos bandeja;

  AvisosController(BandejaDeAvisos bandeja) {
    this.bandeja = bandeja;
  }

  @GetMapping
  Pagina<BandejaDeAvisos.Aviso> listar(@RequestParam(defaultValue = "false") boolean soloSinLeer, @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamano) {
    return bandeja.listar(soloSinLeer, pagina, tamano);
  }

  @GetMapping("/sin-leer")
  SinLeer sinLeer() {
    return new SinLeer(bandeja.sinLeer());
  }

  @PutMapping("/{id}/lectura")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void leer(@PathVariable long id) {
    bandeja.leer(id);
  }

  @PutMapping("/lectura")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void leerTodos(@RequestParam long hasta) {
    bandeja.leerTodos(hasta);
  }
}
