package ec.edu.uteq.sgac.acceso.inicio;

import ec.edu.uteq.sgac.acceso.catalogos.Estructura;
import ec.edu.uteq.sgac.acceso.catalogos.Estructura.EdicionAsignatura;
import ec.edu.uteq.sgac.acceso.catalogos.Estructura.EdicionCarrera;
import ec.edu.uteq.sgac.acceso.catalogos.Estructura.EdicionUnidad;
import ec.edu.uteq.sgac.acceso.catalogos.Periodos;
import ec.edu.uteq.sgac.acceso.catalogos.Periodos.EdicionPeriodo;
import ec.edu.uteq.sgac.acceso.catalogos.Responsables;
import ec.edu.uteq.sgac.acceso.cuentas.Cuentas;
import ec.edu.uteq.sgac.acceso.cuentas.Cuentas.NuevoRol;
import ec.edu.uteq.sgac.acceso.cuentas.DatosCuenta;
import ec.edu.uteq.sgac.comun.seguridad.Roles;
import java.text.Normalizer;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Datos ficticios para probar el sistema, solo con el perfil «demo» y en una base sin catálogos. Se registran con los mismos
 * servicios que usa la aplicación. Ninguna persona es real.
 */
@Component
@Profile("demo")
@Order(2)
class DatosDeDemostracion implements ApplicationRunner {
  private static final Logger REGISTRO = LoggerFactory.getLogger(DatosDeDemostracion.class);

  private final Cuentas cuentas;
  private final Estructura estructura;
  private final Periodos periodos;
  private final Responsables responsables;
  private final String clave;
  private int cedula = 1200000000;

  DatosDeDemostracion(Cuentas cuentas, Estructura estructura, Periodos periodos, Responsables responsables, @Value("${SGAC_DEMO_CLAVE}") String clave) {
    this.cuentas = cuentas;
    this.estructura = estructura;
    this.periodos = periodos;
    this.responsables = responsables;
    this.clave = clave;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (!estructura.unidades().isEmpty()) return;

    int facultad = estructura.registrar(new EdicionUnidad("Facultad de Ciencias de la Computación y Diseño Digital")).id();
    int software = estructura.registrar(new EdicionCarrera(facultad, "SOF", "Ingeniería de Software")).id();
    int telematica = estructura.registrar(new EdicionCarrera(facultad, "TEL", "Telemática")).id();
    int objetos = asignatura(software, "SOF-201", "Programación Orientada a Objetos", 2);
    int estructuras = asignatura(software, "SOF-301", "Estructuras de Datos", 3);
    int bases = asignatura(software, "SOF-302", "Base de Datos I", 3);
    int redes = asignatura(telematica, "TEL-301", "Redes de Computadores", 3);

    periodos.registrar(new EdicionPeriodo("2026-2027 (I)", LocalDate.of(2026, 5, 4), LocalDate.of(2026, 9, 18)));
    int vigente = periodos.registrar(new EdicionPeriodo("2026-2027 (II)", LocalDate.of(2026, 10, 19), LocalDate.of(2027, 2, 26))).id();
    periodos.marcarVigente(vigente);

    int laura = persona("Laura", "Paredes", new NuevoRol(Roles.DOCENTE, facultad, null));
    int pedro = persona("Pedro", "Molina", new NuevoRol(Roles.DOCENTE, facultad, null));
    persona("Rosa", "Villamar", new NuevoRol(Roles.DOCENTE, facultad, null));
    persona("Jorge", "Salazar", new NuevoRol(Roles.DOCENTE, facultad, null), new NuevoRol(Roles.COORDINADOR, null, software));
    persona("Irene", "Bravo", new NuevoRol(Roles.COORDINADOR, null, telematica));
    persona("Alonso", "Murillo", new NuevoRol(Roles.DECANO, facultad, null));
    persona("Gabriela", "Zambrano", new NuevoRol(Roles.GESTOR_NORMATIVO, null, null));
    persona("Marco", "Cedeño", new NuevoRol(Roles.ADMINISTRADOR, null, null));
    persona("María", "Ríos", new NuevoRol(Roles.ESTUDIANTE, null, null));
    persona("Carlos", "Andrade", new NuevoRol(Roles.ESTUDIANTE, null, null));

    responsables.asignar(new Responsables.Asignacion(objetos, vigente, laura));
    responsables.asignar(new Responsables.Asignacion(bases, vigente, laura));
    responsables.asignar(new Responsables.Asignacion(estructuras, vigente, pedro));
    responsables.asignar(new Responsables.Asignacion(redes, vigente, pedro));
    REGISTRO.info("Se cargaron los datos ficticios de demostración");
  }

  private int asignatura(int carrera, String codigo, String nombre, int nivel) {
    return estructura.registrar(new EdicionAsignatura(carrera, codigo, nombre, nivel)).id();
  }

  private int persona(String nombres, String apellidos, NuevoRol... roles) {
    cedula++;
    int id = cuentas.crear(new DatosCuenta(String.valueOf(cedula), nombres, apellidos, correo(nombres, apellidos)), clave, false);
    for (NuevoRol r : roles) cuentas.agregarRol(id, r);
    return id;
  }

  private static String correo(String nombres, String apellidos) {
    return Normalizer.normalize(nombres + "." + apellidos, Normalizer.Form.NFD).replaceAll("\\p{M}", "") + "@uteq.edu.ec";
  }
}
