package com.br.avisoferias.periodo;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.avisoferias.AvisoFeriasApplication;
import com.br.avisoferias.MongoTemporarioConfig;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

@Testcontainers
class ReinicioDaAplicacaoTests {

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer(MongoTemporarioConfig.IMAGEM);

    @Test
    void periodosContinuamNaListaEmOrdemDepoisDeReiniciar() {
        List<Periodo> antes;
        try (ConfigurableApplicationContext aplicacao = iniciar()) {
            PeriodoService service = aplicacao.getBean(PeriodoService.class);
            service.cadastrar("2999-09-20");
            service.cadastrar("2999-04-01");
            antes = service.listar();
        }

        try (ConfigurableApplicationContext aplicacao = iniciar()) {
            assertThat(aplicacao.getBean(PeriodoService.class).listar())
                    .isEqualTo(antes)
                    .extracting(Periodo::dataInicio)
                    .containsExactly(LocalDate.parse("2999-04-01"), LocalDate.parse("2999-09-20"));
        }
    }

    private static ConfigurableApplicationContext iniciar() {
        // argumento de linha de comando: precede qualquer outra configuração de conexão
        return new SpringApplicationBuilder(AvisoFeriasApplication.class)
                .run("--spring.mongodb.uri=" + MONGO.getReplicaSetUrl("avisoFerias"), "--server.port=0");
    }
}
