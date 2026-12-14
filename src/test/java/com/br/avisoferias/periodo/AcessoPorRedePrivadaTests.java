package com.br.avisoferias.periodo;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.br.avisoferias.MongoTemporarioConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(properties = {
        "aviso-ferias.acesso.hosts-permitidos=100.83.72.100",
        "aviso-ferias.acesso.redes-permitidas=100.64.0.0/10"})
@AutoConfigureMockMvc
@Import(MongoTemporarioConfig.class)
class AcessoPorRedePrivadaTests {

    private static final String HOST = "100.83.72.100:9999";

    @Autowired
    private MockMvc mockMvc;

    private static RequestPostProcessor de(String ip) {
        return requisicao -> {
            requisicao.setRemoteAddr(ip);
            return requisicao;
        };
    }

    @Test
    void hostEOrigemConfiguradosSaoAceitos() throws Exception {
        mockMvc.perform(get("/").header("Host", HOST).with(de("100.90.1.2")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/").header("Host", HOST).with(de("100.83.72.100")))
                .andExpect(status().isOk());
    }

    @Test
    void origemForaDaRedeEhRecusada() throws Exception {
        mockMvc.perform(get("/").header("Host", HOST).with(de("100.128.0.1")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/").header("Host", HOST).with(de("192.0.2.10")))
                .andExpect(status().isForbidden());
    }

    @Test
    void outroHostEhRecusadoMesmoDaRedePermitida() throws Exception {
        mockMvc.perform(get("/").header("Host", "100.83.72.101:9999").with(de("100.90.1.2")))
                .andExpect(status().isForbidden());
    }

    @Test
    void alteracaoComOrigemDeOutroSiteEhRecusada() throws Exception {
        mockMvc.perform(post("/periodos").param("dataInicio", "2999-08-01")
                        .header("Host", HOST).header("Origin", "http://exemplo.invalid")
                        .with(de("100.90.1.2")))
                .andExpect(status().isForbidden());
    }
}
