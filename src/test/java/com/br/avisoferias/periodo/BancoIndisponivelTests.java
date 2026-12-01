package com.br.avisoferias.periodo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.br.avisoferias.MongoTemporarioConfig;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

// Container próprio, que o teste pausa para simular a queda do banco.
@Testcontainers
@SpringBootTest(properties = "aviso-ferias.mongodb.limite-de-espera=1s")
@AutoConfigureMockMvc
@DirtiesContext
class BancoIndisponivelTests {

    @Container
    @ServiceConnection
    static final MongoDBContainer MONGO = new MongoDBContainer(MongoTemporarioConfig.IMAGEM);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PeriodoService service;

    @Test
    void nenhumaOperacaoEhConfirmadaEAPaginaInformaOErro() throws Exception {
        service.cadastrar("2999-07-05");
        String id = service.listar().getFirst().id();

        MONGO.getDockerClient().pauseContainerCmd(MONGO.getContainerId()).exec();
        try {
            List<MockHttpServletRequestBuilder> requisicoes = List.of(
                    get("/"),
                    get("/periodos/{id}/editar", id),
                    post("/periodos").param("dataInicio", "2999-08-01"),
                    post("/periodos").param("dataInicio", ""),
                    post("/periodos/{id}", id).param("dataInicio", "2999-09-01"),
                    post("/periodos/{id}/excluir", id));
            for (MockHttpServletRequestBuilder requisicao : requisicoes) {
                long inicio = System.nanoTime();
                mockMvc.perform(requisicao.header("Host", "localhost:8080"))
                        .andExpect(status().isServiceUnavailable())
                        .andExpect(view().name("erro-banco"))
                        .andExpect(flash().attributeCount(0))
                        .andExpect(content().string(containsString("A operação não foi confirmada.")));
                assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofSeconds(10));
            }
        } finally {
            MONGO.getDockerClient().unpauseContainerCmd(MONGO.getContainerId()).exec();
        }
    }
}
