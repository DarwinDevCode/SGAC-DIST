package ec.edu.uteq.sgac.acceso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;

/** CU-04, CU-05 y CU-06 (RF-002, RF-003, RF-004, RF-053 y RNF-003). */
class CuentasTest extends PruebaDeAcceso {
  @Autowired JdbcClient servicio;

  @Test
  @DisplayName("El registro propio crea la cuenta solo con el rol de estudiante, aunque se pidan otros datos")
  void registroPropio() {
    String correo = estudiante();
    var c = obtener("/api/v1/cuentas/" + idDe(correo), admin).cuerpo();
    assertThat(c.get("roles")).hasSize(1);
    assertThat(c.get("roles").get(0).get("rol").asString()).isEqualTo("ESTUDIANTE");
    assertThat(c.get("debeCambiarClave").asBoolean()).isFalse();
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {"correo|alguien@gmail.com|uteq.edu.ec", "correo|alguien@uteq.edu.ec.otro.com|uteq.edu.ec", "correo|sin-arroba|válido",
      "cedula|12 34|cédula", "nombres|' '|nombres", "clave|corta|8", "clave|mia-1300000001|cédula", "clave|Soy.ANA.VERA.99|correo", "confirmacion|otra|coinciden"})
  @DisplayName("El registro rechaza los datos inválidos e indica el campo")
  void registroInvalido(String campo, String valor, String mensaje) {
    Map<String, String> d = new HashMap<>(Map.of("cedula", "1300000001", "nombres", "Ana", "apellidos", "Vera", "correo", "ana.vera@uteq.edu.ec", "clave", CLAVE, "confirmacion", CLAVE));
    d.put(campo, valor);
    var r = enviar("/api/v1/cuentas/estudiantes", null, d);
    assertThat(r.estado()).isEqualTo(400);
    assertThat(r.error(campo)).contains(mensaje);
  }

  @Test
  @DisplayName("Admite contraseñas de 64 caracteres o más, con espacios y tildes")
  void claveLarga() {
    String correo = "larga" + numero() + "@uteq.edu.ec";
    String clave = "una frase larga con tildes: canción, ñandú y árbol. ".repeat(2).strip();
    assertThat(clave.length()).isGreaterThan(64);
    assertThat(enviar("/api/v1/cuentas/estudiantes", null, Map.of("cedula", "13900" + numero(), "nombres", "Ana", "apellidos", "Vera", "correo", correo,
        "clave", clave, "confirmacion", clave)).estado()).isEqualTo(201);
    assertThat(ingresar(correo, clave).estado()).isEqualTo(200);
  }

  @Test
  @DisplayName("Una cuenta pendiente, aunque tenga contraseña, no ingresa ni renueva hasta activarse")
  void cuentaPendiente() {
    String correo = estudiante();
    var renovacion = ingresar(correo, CLAVE).original().getCookie("sgac_renovacion");
    PROPIETARIO.sql("UPDATE seguridad.usuario SET estado = 'PENDIENTE' WHERE correo = :c").param("c", correo).update();
    assertThat(ingresar(correo, CLAVE).estado()).isEqualTo(401);
    assertThat(pedir(HttpMethod.POST, "/api/v1/sesion/renovacion", null, null, renovacion).estado()).isEqualTo(401);
    assertThat(cambiar("/api/v1/cuentas/" + idDe(correo) + "/estado", admin, Map.of("activa", true)).estado()).isEqualTo(200);
    assertThat(ingresar(correo, CLAVE).estado()).isEqualTo(200);
  }

  @Test
  @DisplayName("No se repite un correo ni una cédula, sin distinguir mayúsculas")
  void repetidos() {
    String correo = estudiante();
    String cedula = obtener("/api/v1/cuentas/" + idDe(correo), admin).texto("cedula");
    var r = enviar("/api/v1/cuentas", admin, Map.of("cedula", cedula, "nombres", "Ana", "apellidos", "Vera", "correo", correo.toUpperCase()));
    assertThat(r.estado()).isEqualTo(400);
    assertThat(r.error("correo")).contains("ya tiene una cuenta");
    assertThat(r.error("cedula")).contains("ya tiene una cuenta");
  }

  @ParameterizedTest
  @ValueSource(strings = {"ESTUDIANTE", "DOCENTE", "COORDINADOR", "DECANO", "GESTOR_NORMATIVO"})
  @DisplayName("Solo el administrador gestiona cuentas y catálogos")
  void soloAdministrador(String rol) {
    String token = LlavesDePrueba.token(idDe(CORREO_ADMIN), rol);
    for (String ruta : List.of("/api/v1/cuentas", "/api/v1/cuentas/1", "/api/v1/cuentas/1/historial", "/api/v1/unidades", "/api/v1/carreras",
        "/api/v1/asignaturas", "/api/v1/docentes", "/api/v1/responsables?periodo=1")) {
      assertThat(obtener(ruta, token).estado()).as(ruta).isEqualTo(403);
      assertThat(obtener(ruta, null).estado()).as(ruta).isEqualTo(401);
    }
    assertThat(enviar("/api/v1/mantenimiento/republicacion", token, null).estado()).isEqualTo(403);
    assertThat(obtener("/api/v1/periodos", token).estado()).as("los períodos se muestran a todos").isEqualTo(200);
    assertThat(cambiar("/api/v1/periodos/1/vigente", token, null).estado()).as("pero solo el administrador los cambia").isEqualTo(403);
  }

  @Test
  @DisplayName("El administrador crea una cuenta con contraseña temporal, la edita y la desactiva sin borrarla")
  void cicloDeVida() {
    var creada = enviar("/api/v1/cuentas", admin, Map.of("cedula", "1400000001", "nombres", "  Rosa   Elena ", "apellidos", "Mora", "correo", "Rosa.Mora@uteq.edu.ec"));
    assertThat(creada.estado()).isEqualTo(201);
    var c = creada.cuerpo().get("cuenta");
    int id = c.get("id").asInt();
    assertThat(c.get("nombres").asString()).isEqualTo("Rosa Elena");
    assertThat(ingresar("rosa.mora@uteq.edu.ec", creada.texto("claveTemporal")).cuerpo().get("debeCambiarClave").asBoolean()).isTrue();

    var editada = cambiar("/api/v1/cuentas/" + id, admin, Map.of("cedula", "1400000001", "nombres", "Rosa", "apellidos", "Mora Paz", "correo", "rosa.mora@uteq.edu.ec"));
    assertThat(editada.texto("apellidos")).isEqualTo("Mora Paz");
    assertThat(cambiar("/api/v1/cuentas/" + id + "/estado", admin, Map.of("activa", false)).cuerpo().get("activa").asBoolean()).isFalse();
    assertThat(cambiar("/api/v1/cuentas/" + id + "/estado", admin, Map.of()).estado()).isEqualTo(400);

    var historial = obtener("/api/v1/cuentas/" + id + "/historial", admin).cuerpo();
    assertThat(historial.valueStream().map(h -> h.get("operacion").asString())).containsExactly("Cuenta desactivada", "Datos actualizados", "Cuenta creada");
    assertThat(historial.get(1).get("detalle").asString()).isEqualTo("nombres, apellidos");
    assertThat(historial.get(0).get("autor").asString()).isEqualTo("Administrador del sistema");
    assertThat(obtener("/api/v1/cuentas/999999", admin).estado()).isEqualTo(404);
  }

  @Test
  @DisplayName("Cada rol exige su ámbito y no se repite")
  void rolesConAmbito() {
    int id = idDe(estudiante());
    int unidad = unidad();
    int carrera = carrera(unidad);
    String ruta = "/api/v1/cuentas/" + id + "/roles";
    assertThat(enviar(ruta, admin, Map.of("rol", "COORDINADOR")).error("idCarrera")).isNotEmpty();
    assertThat(enviar(ruta, admin, Map.of("rol", "DECANO")).error("idUnidad")).isNotEmpty();
    assertThat(enviar(ruta, admin, Map.of("rol", "DOCENTE")).error("idUnidad")).isNotEmpty();
    assertThat(enviar(ruta, admin, Map.of("rol", "RECTOR")).error("rol")).isNotEmpty();
    assertThat(enviar(ruta, admin, Map.of("rol", "COORDINADOR", "idCarrera", carrera)).estado()).isEqualTo(200);
    assertThat(enviar(ruta, admin, Map.of("rol", "COORDINADOR", "idCarrera", carrera)).estado()).isEqualTo(409);
    assertThat(enviar(ruta, admin, Map.of("rol", "COORDINADOR", "idCarrera", carrera(unidad))).estado()).isEqualTo(200);
    assertThat(enviar(ruta, admin, Map.of("rol", "DECANO", "idUnidad", unidad)).estado()).isEqualTo(200);
    var c = enviar(ruta, admin, Map.of("rol", "DOCENTE", "idUnidad", unidad)).cuerpo();
    assertThat(c.get("roles")).hasSize(5);
    assertThat(c.get("roles").valueStream().filter(r -> r.get("rol").asString().equals("DOCENTE")).findFirst().orElseThrow().get("ambito").asString()).startsWith("Unidad");

    int docente = c.get("roles").valueStream().filter(r -> r.get("rol").asString().equals("DOCENTE")).findFirst().orElseThrow().get("idAsignacion").asInt();
    assertThat(pedir(HttpMethod.DELETE, ruta + "/" + docente, admin, null).cuerpo().get("roles")).hasSize(4);
    assertThat(pedir(HttpMethod.DELETE, ruta + "/" + docente, admin, null).estado()).isEqualTo(404);
    assertThat(PROPIETARIO.sql("SELECT activo FROM academico.docente WHERE id_docente = :id").param("id", id).query(Boolean.class).single()).isFalse();
  }

  @Test
  @DisplayName("El administrador no puede desactivarse ni retirarse su rol")
  void propiaCuenta() {
    int id = idDe(CORREO_ADMIN);
    int asignacion = obtener("/api/v1/cuentas/" + id, admin).cuerpo().get("roles").get(0).get("idAsignacion").asInt();
    assertThat(cambiar("/api/v1/cuentas/" + id + "/estado", admin, Map.of("activa", false)).estado()).isEqualTo(409);
    assertThat(pedir(HttpMethod.DELETE, "/api/v1/cuentas/" + id + "/roles/" + asignacion, admin, null).estado()).isEqualTo(409);
  }

  @Test
  @DisplayName("La búsqueda no distingue tildes, filtra y pagina, y trata los comodines como texto")
  void busqueda() {
    enviar("/api/v1/cuentas", admin, Map.of("cedula", "1500000001", "nombres", "Íñigo", "apellidos", "Zúñiga", "correo", "inigo.zuniga@uteq.edu.ec"));
    assertThat(obtener("/api/v1/cuentas?texto=ZUÑIGA", admin).cuerpo().get("total").asInt()).isEqualTo(1);
    assertThat(obtener("/api/v1/cuentas?texto=zuniga&rol=DOCENTE", admin).cuerpo().get("total").asInt()).isZero();
    assertThat(obtener("/api/v1/cuentas?texto=%25", admin).cuerpo().get("total").asInt()).isZero();
    assertThat(obtener("/api/v1/cuentas?activa=true&tamano=1", admin).cuerpo().get("contenido")).hasSize(1);
    assertThat(obtener("/api/v1/cuentas?tamano=100000", admin).cuerpo().get("tamano").asInt()).isEqualTo(100);
  }

  @Test
  @DisplayName("La auditoría guarda quién y desde dónde, no guarda contraseñas ni datos personales, y el servicio no puede alterarla")
  void auditoria() {
    int id = idDe(estudiante());
    enviar("/api/v1/cuentas/" + id + "/clave", admin, null);
    var fila = PROPIETARIO.sql("SELECT id_usuario, host(ip) AS ip, valor_nuevo::text AS nuevo FROM soporte.auditoria WHERE tabla = 'seguridad.usuario' AND id_registro = :id ORDER BY id_auditoria DESC LIMIT 1")
        .param("id", String.valueOf(id)).query().singleRow();
    assertThat(fila).containsEntry("id_usuario", idDe(CORREO_ADMIN)).containsEntry("ip", "127.0.0.1");
    assertThat(fila.get("nuevo").toString()).contains("no se registra").doesNotContain("argon2");
    assertThatThrownBy(() -> servicio.sql("DELETE FROM soporte.auditoria").update()).isInstanceOf(DataAccessException.class).hasStackTraceContaining("permission denied");
    assertThatThrownBy(() -> PROPIETARIO.sql("DELETE FROM soporte.auditoria").update()).isInstanceOf(DataAccessException.class).hasStackTraceContaining("RNF-003");
    assertThatThrownBy(() -> servicio.sql("DROP TABLE seguridad.rol CASCADE").update()).isInstanceOf(DataAccessException.class);
  }

  @Test
  @DisplayName("Otro servicio obtiene la cuenta de quien hace la solicitud, con su token y sin su cédula; nunca la de otra persona")
  void consultaInterna() {
    int id = idDe(estudiante());
    var r = obtener("/interno/cuentas/" + id, LlavesDePrueba.token(id, "ESTUDIANTE"));
    assertThat(r.estado()).isEqualTo(200);
    assertThat(r.cuerpo().get("idUsuario").asInt()).isEqualTo(id);
    assertThat(r.cuerpo().get("roles")).hasSize(1);
    assertThat(r.cuerpo().toString()).doesNotContain("cedula", "clave");
    assertThat(obtener("/interno/cuentas/" + id, admin).estado()).isEqualTo(403);
  }

  @Test
  @DisplayName("La base rechaza un ámbito que no corresponde al rol, aunque el servicio no lo detecte")
  void ambitoEnLaBase() {
    assertThatThrownBy(() -> PROPIETARIO.sql("INSERT INTO seguridad.usuario_rol (id_usuario, id_rol) SELECT :id, id_rol FROM seguridad.rol WHERE codigo = 'DECANO'")
        .param("id", idDe(CORREO_ADMIN)).update()).hasStackTraceContaining("RF-004");
  }
}
