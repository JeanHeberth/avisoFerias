package com.br.avisoferias.aviso;

import java.time.Instant;
import java.time.LocalDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Tentativa de aviso no histórico, sem o endereço de e-mail. O id combina período e dia: o índice
 * de _id, que o MongoDB sempre mantém, impede um segundo aviso do mesmo período no mesmo dia.
 */
@Document("avisos")
public record Aviso(@Id String id, String periodoId, LocalDate dia, Instant horario, ResultadoDoAviso resultado) {

    static Aviso pendente(String periodoId, LocalDate dia, Instant horario) {
        return new Aviso(periodoId + ":" + dia, periodoId, dia, horario, ResultadoDoAviso.PENDENTE);
    }
}
