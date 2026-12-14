package com.br.avisoferias.periodo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.br.avisoferias.MongoTemporarioConfig;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(MongoTemporarioConfig.class)
class OrigemLocalTests {

    private static final LocalDate DATA = LocalDate.parse("2999-07-05");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private PeriodoRepository repository;

    private String id;

    @BeforeEach
    void prepararUmPeriodo() {
        mongoTemplate.remove(new Query(), Periodo.class);
        id = repository.insert(new Periodo(null, DATA)).id();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://exemplo.invalid", "null", "http://localhost:3000",
            "https://localhost:8080", "http://127.0.0.1:8080", "http://localhost:8080.exemplo.invalid"})
    void alteracaoVindaDeOutraOrigemEhRecusada(String origem) throws Exception {
        mockMvc.perform(post("/periodos").param("dataInicio", "2999-08-01")
                        .header("Host", "localhost:8080").header("Origin", origem))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/periodos/{id}", id).param("dataInicio", "2999-08-01")
                        .header("Host", "localhost:8080").header("Origin", origem))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/periodos/{id}/excluir", id)
                        .header("Host", "localhost:8080").header("Origin", origem))
                .andExpect(status().isForbidden());

        assertThat(repository.findAll()).containsExactly(new Periodo(id, DATA));
    }

    @ParameterizedTest
    @ValueSource(strings = {"exemplo.invalid:8080", "localhost.exemplo.invalid", "192.168.0.10:8080"})
    void hostQueNaoEhLocalEhRecusadoAteNaLeitura(String host) throws Exception {
        mockMvc.perform(get("/").header("Host", host))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/periodos/{id}/excluir", id)
                        .header("Host", host).header("Origin", "http://" + host))
                .andExpect(status().isForbidden());

        assertThat(repository.findAll()).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/periodos/{id}/editar", "/estilo.css"})
    void respostasNaoPodemSerExibidasEmFrame(String caminho) throws Exception {
        mockMvc.perform(get(caminho, id).header("Host", "localhost:8080"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Content-Security-Policy", "frame-ancestors 'none'"));
    }

    @Test
    void conexaoDeOutraMaquinaEhRecusadaMesmoComHostLocal() throws Exception {
        mockMvc.perform(post("/periodos/{id}/excluir", id).header("Host", "localhost:8080")
                        .with(requisicao -> {
                            requisicao.setRemoteAddr("192.0.2.10");
                            return requisicao;
                        }))
                .andExpect(status().isForbidden());

        assertThat(repository.findAll()).hasSize(1);
    }

    @Test
    void redePrivadaSemConfiguracaoEhRecusada() throws Exception {
        mockMvc.perform(get("/").header("Host", "100.83.72.100:9999")
                        .with(requisicao -> {
                            requisicao.setRemoteAddr("100.90.1.2");
                            return requisicao;
                        }))
                .andExpect(status().isForbidden());
    }

    @Test
    void requisicaoSemHostEhRecusada() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({"localhost:8080, http://localhost:8080", "127.0.0.1:8080, http://127.0.0.1:8080"})
    void alteracaoDaPropriaPaginaEhAceita(String host, String origem) throws Exception {
        mockMvc.perform(post("/periodos/{id}/excluir", id)
                        .header("Host", host).header("Origin", origem))
                .andExpect(redirectedUrl("/"));

        assertThat(repository.findAll()).isEmpty();
    }
}
