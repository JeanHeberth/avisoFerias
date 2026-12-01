package com.br.avisoferias.inicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.Duration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Requisições e verificações da página usadas nos testes de inicialização. */
final class PaginaDeTeste {

    private PaginaDeTeste() {
    }

    static ResultActions abrirLista(MockMvc mockMvc) throws Exception {
        return enviar(mockMvc, get("/"));
    }

    static ResultActions cadastrar(MockMvc mockMvc, String data) throws Exception {
        return enviar(mockMvc, post("/periodos").param("dataInicio", data));
    }

    static ResultActions enviar(MockMvc mockMvc, MockHttpServletRequestBuilder requisicao) throws Exception {
        return mockMvc.perform(requisicao.header("Host", "localhost:8080"));
    }

    static void mostraErroDoBanco(ResultActions resposta) throws Exception {
        resposta.andExpect(status().isServiceUnavailable())
                .andExpect(view().name("erro-banco"))
                .andExpect(flash().attributeCount(0))
                .andExpect(content().string(containsString("A operação não foi confirmada.")));
    }

    /** Espera o driver perceber que o banco voltou. */
    static void esperarAPaginaVoltar(MockMvc mockMvc) throws Exception {
        long limite = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        int codigo;
        do {
            codigo = abrirLista(mockMvc).andReturn().getResponse().getStatus();
        } while (codigo != 200 && System.nanoTime() < limite);
        assertThat(codigo).isEqualTo(200);
    }
}
