package com.br.avisoferias.periodo;

import java.time.LocalDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/** Período de férias. A data é única: veja o índice garantido em {@link PeriodoService}. */
@Document("periodos")
public record Periodo(@Id String id, LocalDate dataInicio) {
}
