package com.br.avisoferias.aviso;

import java.time.Instant;
import java.time.LocalDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Aviso de um período num dia, sem o endereço de e-mail. O id combina período e dia: o índice
 * de _id, que o MongoDB sempre mantém, impede um segundo registro do mesmo período no mesmo dia.
 * O horário, o resultado e a data de início são os da última tentativa. Registros antigos não têm
 * data de início nem número de tentativas.
 */
@Document("avisos")
public record Aviso(@Id String id, String periodoId, LocalDate dia, Instant horario, ResultadoDoAviso resultado,
        LocalDate dataInicio, Integer tentativas) {

    static Aviso pendente(String periodoId, LocalDate dia, LocalDate dataInicio, Instant horario) {
        return new Aviso(periodoId + ":" + dia, periodoId, dia, horario, ResultadoDoAviso.PENDENTE, dataInicio, 1);
    }
}
