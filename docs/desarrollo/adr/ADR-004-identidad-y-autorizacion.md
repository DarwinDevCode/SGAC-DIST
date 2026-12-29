# ADR-004 · Identidad propia con tokens firmados

**Estado:** Propuesta · 24/12/2026

## Contexto

Los servicios deben saber quién llama, con qué rol y en qué ámbito. El modelo de datos ya contempla contraseñas derivadas, bloqueo y restablecimiento. La ERS define seis roles base con ámbito y dos contextuales.

## Decisión

- **Acceso** emite tokens de 15 minutos firmados con clave asimétrica (RS256) y publica la clave pública.
- El token lleva el identificador, **un rol activo** y su ámbito.
- La renovación usa una *cookie* `HttpOnly`, `Secure` y `SameSite=Strict`. Al renovar se vuelve a comprobar que la cuenta siga activa y que la contraseña no haya cambiado.
- Cada servicio valida el token y aplica rol y ámbito. Los roles contextuales se comprueban contra sus propios registros.

Se usan las piezas de Spring Security, sin criptografía propia.

## Alternativas

- **Keycloak**, como el PFC. Es un producto probado y evita emitir tokens. Pero duplica las cuentas (el modelo ya las tiene), suma otra aplicación y otra base, y no resuelve el ámbito ni los roles contextuales, que son la parte difícil.
- **Sesiones compartidas:** crean una dependencia común entre todos los servicios.
- **HS256, como SGAC-FINAL:** cualquiera que valide un token también podría emitirlo.

## Consecuencias

- Quitar un rol tarda hasta 15 minutos en tener efecto en una sesión abierta. Las operaciones más sensibles pueden comprobarlo con la copia local.
- Cerrar sesión borra la *cookie*; el token ya emitido vence solo.
- **Cuándo cambiar a Keycloak:** si la rúbrica lo exige o si se aprueba el ingreso con cuenta institucional (RF-049).

## Relación

RF-001 a RF-004, RF-020, RF-027, RNF-001, RNF-002, RNF-019 · identidad distribuida · DA-03 y DA-06.
