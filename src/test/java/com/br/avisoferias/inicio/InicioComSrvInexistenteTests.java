package com.br.avisoferias.inicio;

import static com.br.avisoferias.inicio.PaginaDeTeste.abrirLista;
import static com.br.avisoferias.inicio.PaginaDeTeste.cadastrar;
import static com.br.avisoferias.inicio.PaginaDeTeste.mostraErroDoBanco;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "aviso-ferias.mongodb.limite-de-espera=1s",
        "spring.mongodb.uri=mongodb+srv://usuario-ficticio:senha-ficticia@cluster.exemplo.invalid/avisoFerias"})
@AutoConfigureMockMvc
class InicioComSrvInexistenteTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void iniciaComHostQueNaoResolveEAPaginaInformaOErro() throws Exception {
        mostraErroDoBanco(abrirLista(mockMvc));
        mostraErroDoBanco(cadastrar(mockMvc, "2999-07-05"));
    }
}
