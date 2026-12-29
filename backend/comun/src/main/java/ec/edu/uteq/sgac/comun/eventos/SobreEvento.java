package ec.edu.uteq.sgac.comun.eventos;

import java.time.OffsetDateTime;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/**
 * Sobre común de los eventos (B1, sección 4). «datos» lleva el estado completo del registro.
 *
 * @param secuencia número creciente del productor: un consumidor descarta el cambio más antiguo que el que ya aplicó
 */
public record SobreEvento(UUID idEvento, String tipo, int version, OffsetDateTime fechaHora, String productor, long secuencia, JsonNode datos) {}
