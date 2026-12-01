package com.br.avisoferias.aviso;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import java.time.Duration;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

@Component
public class HistoricoDeAvisos {

    static final Duration INTERVALO_ENTRE_TENTATIVAS = Duration.ofMinutes(15);

    /**
     * O horário é gravado alguns instantes depois do disparo do agendador. Sem a folga, a repetição
     * ficaria para o disparo seguinte, 16 minutos depois.
     */
    private static final Duration FOLGA = Duration.ofSeconds(5);

    private final MongoTemplate mongoTemplate;

    public HistoricoDeAvisos(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    /**
     * Grava a reserva antes do envio: um registro novo ou a retomada de uma {@code FALHA} cuja
     * última tentativa tem 15 minutos ou mais. Cada caso é uma única gravação condicional, e só
     * uma das execuções simultâneas vence. Devolve {@code false} se nada pode ser enviado: o
     * período já tem aviso no dia que não pode ser repetido, ou outro registro do dia, que não é
     * {@code FALHA}, tem a mesma data de início. Outras falhas do banco são propagadas: sem a
     * reserva gravada, nada pode ser enviado.
     */
    boolean reservar(Aviso aviso) {
        Aviso anterior = mongoTemplate.findById(aviso.id(), Aviso.class);
        // evita gravar a cada minuto; quem decide a disputa é a gravação condicional
        if (anterior != null && anterior.resultado() != ResultadoDoAviso.FALHA) {
            return false;
        }
        garantirIndiceDaData();
        try {
            if (anterior == null) {
                // insert, e não save: uma reserva existente nunca é sobrescrita
                mongoTemplate.insert(aviso);
                return true;
            }
            return retomarFalha(aviso);
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    void registrarResultado(Aviso aviso, ResultadoDoAviso resultado) {
        mongoTemplate.updateFirst(
                query(where("id").is(aviso.id())), Update.update("resultado", resultado), Aviso.class);
    }

    private boolean retomarFalha(Aviso aviso) {
        return mongoTemplate.updateFirst(
                query(where("id").is(aviso.id())
                        .and("resultado").is(ResultadoDoAviso.FALHA)
                        .and("horario").lte(aviso.horario().minus(INTERVALO_ENTRE_TENTATIVAS).plus(FOLGA))),
                Update.update("resultado", ResultadoDoAviso.PENDENTE)
                        .set("horario", aviso.horario())
                        .set("dataInicio", aviso.dataInicio())
                        .inc("tentativas", 1),
                Aviso.class)
                .getModifiedCount() == 1;
    }

    /**
     * No máximo um registro enviado ou possivelmente enviado por dia e data de início, mesmo entre
     * períodos diferentes (excluído e recadastrado). Uma {@code FALHA} fica fora do índice e não
     * ocupa a data; os registros antigos, sem data de início, também ficam fora. O índice é
     * garantido antes de cada reserva, como o de períodos: sem ele, nada é enviado.
     */
    private void garantirIndiceDaData() {
        mongoTemplate.indexOps(Aviso.class).createIndex(new Index()
                .on("dia", Sort.Direction.ASC)
                .on("dataInicio", Sort.Direction.ASC)
                .named("diaEDataSemFalha")
                .unique()
                .partial(PartialIndexFilter.of(where("dataInicio").exists(true)
                        .and("resultado").in(
                                ResultadoDoAviso.PENDENTE.name(),
                                ResultadoDoAviso.ENVIADO.name(),
                                ResultadoDoAviso.INCERTO.name()))));
    }
}
