package ec.edu.uteq.sgac.acceso.inicio;

import ec.edu.uteq.sgac.acceso.cuentas.Cuentas;
import ec.edu.uteq.sgac.acceso.cuentas.DatosCuenta;
import ec.edu.uteq.sgac.acceso.cuentas.PropiedadesAcceso;
import ec.edu.uteq.sgac.acceso.cuentas.RepositorioCuentas;
import ec.edu.uteq.sgac.comun.seguridad.Roles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** Crea la primera cuenta de administrador con los datos de las variables de entorno. Debe cambiar su contraseña al ingresar. */
@Component
@Order(1)
class PrimerAdministrador implements ApplicationRunner {
  private static final Logger REGISTRO = LoggerFactory.getLogger(PrimerAdministrador.class);

  private final Cuentas cuentas;
  private final RepositorioCuentas repositorio;
  private final PropiedadesAcceso.Administrador datos;

  PrimerAdministrador(Cuentas cuentas, RepositorioCuentas repositorio, PropiedadesAcceso p) {
    this.cuentas = cuentas;
    this.repositorio = repositorio;
    this.datos = p.administrador();
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (repositorio.hayAdministrador()) return;
    if (!StringUtils.hasText(datos.correo()) || !StringUtils.hasText(datos.cedula()) || !StringUtils.hasText(datos.clave())) {
      REGISTRO.warn("No hay ningún administrador. Define SGAC_ADMIN_CORREO, SGAC_ADMIN_CEDULA y SGAC_ADMIN_CLAVE y reinicia el servicio.");
      return;
    }
    int id = cuentas.crear(new DatosCuenta(datos.cedula(), "Administrador", "del sistema", datos.correo()), datos.clave(), true);
    cuentas.agregarRol(id, new Cuentas.NuevoRol(Roles.ADMINISTRADOR, null, null));
    REGISTRO.info("Se creó la primera cuenta de administrador");
  }
}
