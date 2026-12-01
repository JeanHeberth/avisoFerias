package com.br.avisoferias.inicio;

import static com.br.avisoferias.inicio.PaginaDeTeste.abrirLista;
import static com.br.avisoferias.inicio.PaginaDeTeste.cadastrar;
import static com.br.avisoferias.inicio.PaginaDeTeste.esperarAPaginaVoltar;
import static com.br.avisoferias.inicio.PaginaDeTeste.mostraErroDoBanco;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import com.br.avisoferias.MongoTemporarioConfig;
import com.mongodb.client.MongoClients;
import java.util.ArrayList;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

@Testcontainers
@SpringBootTest(properties = "aviso-ferias.mongodb.limite-de-espera=1s")
@AutoConfigureMockMvc
@DirtiesContext
class InicioComBancoInacessivelTests {

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer(MongoTemporarioConfig.IMAGEM);

    private static final PortaDoBanco PORTA = new PortaDoBanco();

    @DynamicPropertySource
    static void bancoNaPortaAindaFechada(DynamicPropertyRegistry registro) {
        registro.add("spring.mongodb.uri",
                () -> "mongodb://127.0.0.1:" + PORTA.numero() + "/avisoFerias?directConnection=true");
    }

    @AfterAll
    static void fecharPorta() throws Exception {
        PORTA.close();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RegistroDeComandos {

        @Bean
        ComandosEnviados comandosEnviados() {
            return new ComandosEnviados();
        }

        @Bean
        MongoClientSettingsBuilderCustomizer observarComandos(ComandosEnviados comandos) {
            return builder -> builder.addCommandListener(comandos);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ComandosEnviados comandos;

    @Test
    void iniciaInformaOErroERecuperaSemReiniciarComOIndiceAntesDaGravacao() throws Exception {
        mostraErroDoBanco(abrirLista(mockMvc));
        mostraErroDoBanco(cadastrar(mockMvc, "2999-07-05"));

        PORTA.abrir(MONGO.getHost(), MONGO.getMappedPort(27017));
        esperarAPaginaVoltar(mockMvc);

        try (var direto = MongoClients.create(MONGO.getReplicaSetUrl("avisoFerias"))) {
            var periodos = direto.getDatabase("avisoFerias").getCollection("periodos");
            // nada foi gravado durante a queda, e ler a lista não cria o índice
            assertThat(periodos.countDocuments()).isZero();
            comandos.limpar();

            cadastrar(mockMvc, "2999-07-05").andExpect(redirectedUrl("/"));

            assertThat(comandos.nomes()).containsExactly("createIndexes", "insert");
            assertThat(periodos.listIndexes().into(new ArrayList<Document>()))
                    .anySatisfy(indice -> {
                        assertThat(indice.get("key", Document.class)).containsOnlyKeys("dataInicio");
                        assertThat(indice.getBoolean("unique")).isTrue();
                    });
            abrirLista(mockMvc).andExpect(content().string(containsString("05/07/2999")));
        }
    }
}
