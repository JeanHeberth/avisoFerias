package com.br.avisoferias.inicio;

import static com.br.avisoferias.inicio.PaginaDeTeste.abrirLista;
import static com.br.avisoferias.inicio.PaginaDeTeste.cadastrar;
import static com.br.avisoferias.inicio.PaginaDeTeste.esperarAPaginaVoltar;
import static com.br.avisoferias.inicio.PaginaDeTeste.mostraErroDoBanco;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import com.br.avisoferias.MongoTemporarioConfig;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

/** Sem rede, até a consulta DNS exigida por uma URI mongodb+srv falha. */
@Testcontainers
@SpringBootTest(properties = {
        "aviso-ferias.mongodb.limite-de-espera=1s",
        // tls=false só porque o MongoDB temporário não usa TLS
        "spring.mongodb.uri=mongodb+srv://cluster." + DnsDeTeste.DOMINIO + "/avisoFerias?tls=false"})
@AutoConfigureMockMvc
@DirtiesContext
class InicioSemRedeComSrvTests {

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer(MongoTemporarioConfig.IMAGEM);

    private static final PortaDoBanco PORTA = new PortaDoBanco();

    @AfterAll
    static void restaurar() throws Exception {
        DnsDeTeste.semRede = true;
        PORTA.close();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class EnderecoDoBancoFicticio {

        @Bean
        MongoClientSettingsBuilderCustomizer resolverBancoFicticio() {
            return builder -> builder.inetAddressResolver(host -> {
                if (!host.equals("banco." + DnsDeTeste.DOMINIO)) {
                    throw new UnknownHostException(host);
                }
                return List.of(InetAddress.getLoopbackAddress());
            });
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void iniciaSemRedeInformaOErroERecuperaSemReiniciar() throws Exception {
        mostraErroDoBanco(abrirLista(mockMvc));
        mostraErroDoBanco(cadastrar(mockMvc, "2999-07-05"));

        PORTA.abrir(MONGO.getHost(), MONGO.getMappedPort(27017));
        DnsDeTeste.portaDoBanco = PORTA.numero();
        DnsDeTeste.semRede = false;
        esperarAPaginaVoltar(mockMvc);

        cadastrar(mockMvc, "2999-07-05").andExpect(redirectedUrl("/"));
        abrirLista(mockMvc).andExpect(content().string(containsString("05/07/2999")));
    }
}
