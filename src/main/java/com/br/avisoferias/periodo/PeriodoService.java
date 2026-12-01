package com.br.avisoferias.periodo;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

@Service
public class PeriodoService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final Pattern FORMATO_DATA = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    private final PeriodoRepository repository;
    private final MongoTemplate mongoTemplate;
    private final Clock clock;
    private final ApplicationEventPublisher eventos;

    public PeriodoService(PeriodoRepository repository, MongoTemplate mongoTemplate, Clock clock,
            ApplicationEventPublisher eventos) {
        this.repository = repository;
        this.mongoTemplate = mongoTemplate;
        this.clock = clock;
        this.eventos = eventos;
    }

    public List<Periodo> listar() {
        return repository.findAllByOrderByDataInicioAsc();
    }

    public Periodo buscar(String id) {
        return repository.findById(id).orElseThrow(PeriodoNaoEncontradoException::new);
    }

    public void cadastrar(String dataInformada) {
        LocalDate dataInicio = validar(dataInformada);
        garantirIndiceUnico();
        try {
            repository.insert(new Periodo(null, dataInicio));
        } catch (DuplicateKeyException e) {
            throw dataRepetida();
        }
        eventos.publishEvent(new PeriodoSalvo());
    }

    public void editar(String id, String dataInformada) {
        LocalDate dataInicio = validar(dataInformada);
        garantirIndiceUnico();
        try {
            // updateFirst não faz upsert: um período excluído nesse meio-tempo não é recriado.
            long encontrados = mongoTemplate.updateFirst(
                    query(where("id").is(id)), Update.update("dataInicio", dataInicio), Periodo.class)
                    .getMatchedCount();
            if (encontrados == 0) {
                throw new PeriodoNaoEncontradoException();
            }
        } catch (DuplicateKeyException e) {
            throw dataRepetida();
        }
        eventos.publishEvent(new PeriodoSalvo());
    }

    public void excluir(String id) {
        if (repository.removeById(id) == 0) {
            throw new PeriodoNaoEncontradoException();
        }
    }

    /**
     * O índice único é o que impede datas repetidas em envios simultâneos; por isso é garantido
     * antes de cada gravação, e não na inicialização, quando o banco pode estar fora. Se já existe,
     * o pedido não altera nada. Fica fora dos blocos que tratam {@link DuplicateKeyException}:
     * uma falha aqui significa que nada pode ser gravado, não que a data informada se repete.
     */
    private void garantirIndiceUnico() {
        mongoTemplate.indexOps(Periodo.class)
                .createIndex(new Index("dataInicio", Sort.Direction.ASC).named("dataInicio").unique());
    }

    private LocalDate validar(String dataInformada) {
        if (dataInformada == null || dataInformada.isBlank()) {
            throw new PeriodoRecusadoException("Informe a data de início.");
        }
        LocalDate dataInicio = converter(dataInformada);
        LocalDate hoje = LocalDate.now(clock.withZone(FUSO));
        if (!dataInicio.isAfter(hoje)) {
            throw new PeriodoRecusadoException("A data de início precisa ser posterior a hoje.");
        }
        return dataInicio;
    }

    private static LocalDate converter(String dataInformada) {
        if (FORMATO_DATA.matcher(dataInformada).matches()) {
            try {
                return LocalDate.parse(dataInformada);
            } catch (DateTimeParseException e) {
                // formato correto, mas a data não existe: cai na recusa abaixo
            }
        }
        throw new PeriodoRecusadoException("Data de início inválida. Informe uma data existente.");
    }

    private static PeriodoRecusadoException dataRepetida() {
        return new PeriodoRecusadoException("Já existe um período com essa data de início.");
    }
}
