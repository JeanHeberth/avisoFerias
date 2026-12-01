package com.br.avisoferias.aviso;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

@Component
public class HistoricoDeAvisos {

    private final MongoTemplate mongoTemplate;

    public HistoricoDeAvisos(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    /**
     * Grava a reserva antes do envio. Devolve {@code false} se o período já tem um aviso no dia.
     * Outras falhas do banco são propagadas: sem a reserva gravada, nada pode ser enviado.
     */
    boolean reservar(Aviso aviso) {
        try {
            // insert, e não save: uma reserva existente nunca é sobrescrita
            mongoTemplate.insert(aviso);
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    void registrarResultado(Aviso aviso, ResultadoDoAviso resultado) {
        mongoTemplate.updateFirst(
                query(where("id").is(aviso.id())), Update.update("resultado", resultado), Aviso.class);
    }
}
