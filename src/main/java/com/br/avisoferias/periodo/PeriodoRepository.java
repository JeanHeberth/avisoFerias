package com.br.avisoferias.periodo;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PeriodoRepository extends MongoRepository<Periodo, String> {

    List<Periodo> findAllByOrderByDataInicioAsc();

    /** Exclui pelo id e informa quantos documentos saíram. */
    long removeById(String id);
}
