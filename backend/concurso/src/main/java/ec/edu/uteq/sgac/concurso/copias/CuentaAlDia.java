package ec.edu.uteq.sgac.concurso.copias;

import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.internas.LlamadaInterna;
import ec.edu.uteq.sgac.comun.internas.LlamadaInterna.ServicioNoDisponible;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Todo cambio queda a nombre de una cuenta. Si es tan reciente que su evento aún no llega, se pide a Acceso antes de atender
 * la operación. Se guarda con la secuencia 0 para que cualquier evento posterior la reemplace.
 */
@Component
class CuentaAlDia implements HandlerInterceptor, WebMvcConfigurer {

  private final CopiaDeCuentas cuentas;
  private final LlamadaInterna acceso;
  private final TransactionTemplate transaccion;

  CuentaAlDia(CopiaDeCuentas cuentas, RestClient.Builder constructor, PlatformTransactionManager t,
      @Value("${sgac.acceso.url}") String url, @Value("${sgac.acceso.espera}") Duration espera) {
    this.cuentas = cuentas;
    this.acceso = new LlamadaInterna("acceso", constructor, url, espera);
    this.transaccion = new TransactionTemplate(t);
  }

  @Override
  public void addInterceptors(InterceptorRegistry r) {
    r.addInterceptor(this).addPathPatterns("/api/**");
  }

  @Override
  public boolean preHandle(HttpServletRequest solicitud, HttpServletResponse respuesta, Object destino) {
    if (!solicitud.getMethod().equals("GET")) UsuarioActual.siHay().filter(u -> !cuentas.tiene(u.id())).ifPresent(this::pedir);
    return true;
  }

  private void pedir(UsuarioActual u) {
    try {
      var cuenta = acceso.consultar(u.token(), CopiaDeCuentas.Cuenta.class, "/interno/cuentas/{id}", u.id());
      transaccion.executeWithoutResult(t -> cuentas.aplicar(cuenta, 0));
    } catch (ServicioNoDisponible e) {
      throw new ReglaException(HttpStatus.SERVICE_UNAVAILABLE, "Tu cuenta es reciente y aún no está disponible aquí. Inténtalo en unos minutos.", Map.of());
    }
  }
}
