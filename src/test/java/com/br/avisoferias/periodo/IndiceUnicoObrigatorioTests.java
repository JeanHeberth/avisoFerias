package com.br.avisoferias.periodo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.br.avisoferias.MongoTemporarioConfig;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@Import(MongoTemporarioConfig.class)
class IndiceUnicoObrigatorioTests {

    private static final LocalDate REPETIDA = LocalDate.parse("2999-07-05");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private PeriodoRepository repository;

    @BeforeEach
    void apagarColecaoEIndices() {
        mongoTemplate.dropCollection(Periodo.class);
    }

    @Test
    void comDatasRepetidasNoBancoOIndiceNaoPodeSerCriadoENadaEhGravado() throws Exception {
        String primeiro = repository.insert(new Periodo(null, REPETIDA)).id();
        String segundo = repository.insert(new Periodo(null, REPETIDA)).id();
        List<Periodo> antes = repository.findAll();

        nadaEhConfirmado(post("/periodos").param("dataInicio", "2999-08-01"));
        nadaEhConfirmado(post("/periodos/{id}", primeiro).param("dataInicio", "2999-09-01"));
        assertThat(repository.findAll()).containsExactlyInAnyOrderElementsOf(antes);

        // a exclusão continua permitida, e a gravação seguinte tenta criar o índice de novo
        enviar(post("/periodos/{id}/excluir", segundo)).andExpect(redirectedUrl("/"));
        enviar(post("/periodos").param("dataInicio", "2999-08-01")).andExpect(redirectedUrl("/"));

        assertThat(repository.findAll()).hasSize(2);
        assertThat(temIndiceUnico()).isTrue();
    }

    @Test
    void comIndiceNaoUnicoNaDataNadaEhGravado() throws Exception {
        mongoTemplate.indexOps(Periodo.class)
                .createIndex(new Index("dataInicio", Sort.Direction.ASC).named("dataInicio"));
        String id = repository.insert(new Periodo(null, REPETIDA)).id();

        nadaEhConfirmado(post("/periodos").param("dataInicio", "2999-08-01"));
        nadaEhConfirmado(post("/periodos/{id}", id).param("dataInicio", "2999-09-01"));

        assertThat(repository.findAll()).containsExactly(new Periodo(id, REPETIDA));
    }

    @Test
    void indiceApagadoComAAplicacaoAbertaEhRecriadoAntesDaGravacao() throws Exception {
        enviar(post("/periodos").param("dataInicio", "2999-07-05")).andExpect(redirectedUrl("/"));
        mongoTemplate.dropCollection(Periodo.class);

        enviar(post("/periodos").param("dataInicio", "2999-07-05")).andExpect(redirectedUrl("/"));

        assertThat(temIndiceUnico()).isTrue();
        enviar(post("/periodos").param("dataInicio", "2999-07-05"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("Já existe um período com essa data de início.")));
    }

    private void nadaEhConfirmado(MockHttpServletRequestBuilder requisicao) throws Exception {
        enviar(requisicao)
                .andExpect(status().isServiceUnavailable())
                .andExpect(view().name("erro-banco"))
                .andExpect(flash().attributeCount(0));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder requisicao)
            throws Exception {
        return mockMvc.perform(requisicao.header("Host", "localhost:8080"));
    }

    private boolean temIndiceUnico() {
        return mongoTemplate.getCollection("periodos").listIndexes().into(new ArrayList<Document>()).stream()
                .anyMatch(indice -> indice.get("key", Document.class).containsKey("dataInicio")
                        && indice.getBoolean("unique", false));
    }
}
