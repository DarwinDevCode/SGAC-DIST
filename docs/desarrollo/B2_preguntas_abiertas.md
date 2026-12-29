# B2 · Preguntas abiertas

**Fecha:** 24/12/2026, actualizado el 28/12/2026. «Mientras tanto» indica cómo se procede hasta tener respuesta. No equivale a una confirmación.

## Necesarias antes de programar

| N.º | Pregunta | A quién | Mientras tanto |
|---|---|---|---|
| **PA-01** | ¿Puedes compartir el **enunciado y la rúbrica** del PFC? Interesa saber si exige un número de servicios, Keycloak o un cliente móvil; qué entiende por «replicación» y «procesamiento distribuido»; y si aceptaría un monolito modular con un servicio separado | Docente | **No empieza el incremento 1.** Los documentos usan el resumen del plan del PFC (A2, sección 5) |
| **PA-02** | El PFC es de tres personas. ¿Tus compañeros aceptan usar este sistema desde E3? ¿Cómo participarían y se repartiría la autoría? | Grupo | **No empieza el incremento 1.** E2 sigue a cargo del grupo y no se toca su repositorio |
| **PA-03** | ¿El tutor y el docente saben que será **un mismo sistema** para ambos? ¿Aceptan el cambio respecto de DIS-03? | Tutor y docente | **No empieza el incremento 1.** No se presenta como aprobado |
| **PA-04** | ¿El modelo v1.1 está cerrado o el tutor aún puede cambiarlo? | Tutor | C-1 a C-5 están aprobados por ti; no se crea ninguna migración hasta iniciar el incremento 1 |
| **PA-05** | ¿Se permite guardar documentos personales en servicios externos? | Tutor | No se usan; volumen propio |
| **PA-06** | ¿La demostración será en tu equipo o en un servidor? ¿Tiene Docker? | Tutor y docente | Tu equipo, con Docker Desktop |

PA-01 a PA-03 **condicionan la arquitectura**: la alternativa B se confirma con esas respuestas y, si el repositorio nuevo no se usara en la asignatura, se vuelve a evaluar la A.

## Resueltas el 25/12/2026 y después

| N.º | Decisión |
|---|---|
| **PA-07** | Repositorio nuevo `sgac`, desde cero, en `Practicas/SGAC-desarrollo`. Será privado; tú crearás el remoto y entregarás la URL |
| PA-04, en parte | Aprobados C-1 a C-5. C-6 no: se conserva la regla de la asignatura ofertada, que Acceso comprueba consultando a Concurso |
| Caso límite del cambio de carrera (28/12/2026) | Concurso avisa a los administradores si la oferta quedó con la carrera anterior; no deshace nada. RF-018 no incluye este aviso |
| Uso de AD_TA-PFC-E1 | Solo consulta; no se copia su código ni se toca E2 |

## Reglas del sistema por confirmar con el cliente

No bloquean el inicio. Se aplica el comportamiento menos restrictivo compatible con la ERS.

| N.º | Pregunta | Mientras tanto | Incremento |
|---|---|---|:-:|
| **PA-08** | La comisión es una por convocatoria (RF-020), pero RN-11 pide un especialista de la materia. ¿Qué se hace con varias asignaturas? (CT-26) | Una comisión por convocatoria | 5 |
| **PA-09** | ¿Un estudiante ya admitido puede desistir antes de la citación? (CT-07) | Sí | 3 |
| **PA-10** | ¿Se avisa al publicar una convocatoria, al designar y al validar u observar actividades? RF-018 no lo menciona (CT-12 a CT-14) | No se avisa; la información se ve en pantalla | 4, 6 y 7 |
| **PA-11** | ¿El aviso del resultado se envía al publicar y no al consolidar? (CT-27) | Al publicar | 5 |
| **PA-12** | ¿Hay una política de contraseñas? ¿El usuario puede cambiar la suya cuando quiera? (CT-18, CT-22) | Contraseña no vacía; cambio obligatorio solo tras un restablecimiento | 1 |

Sobre PA-12, recomiendo pedir un mínimo de longitud: aceptar cualquier contraseña es el comportamiento menos restrictivo, pero también el menos seguro.

## Acciones que solo puedes hacer tú

- **Revocar las credenciales** que estuvieron expuestas en el historial de SGAC-FINAL: base de datos, Cloudinary, correo y clave JWT.
- **Revisar los nueve respaldos** de base de datos guardados en ese repositorio (`backups/`), por si contienen datos personales.
- Decidir si quieres que analice los repositorios de tus compañeros listados en A2.
