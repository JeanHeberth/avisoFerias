package com.br.avisoferias.periodo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.br.avisoferias.MongoTemporarioConfig;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@Import({MongoTemporarioConfig.class, PeriodoPaginaTests.RelogioConfig.class})
class PeriodoPaginaTests {

    /** 23h de 09/03/2027 em São Paulo, quando em UTC já é dia 10. */
    private static final String AGORA = "2027-03-10T02:00:00Z";

    private static final String RECUSA_NAO_FUTURA = "A data de início precisa ser posterior a hoje.";
    private static final String RECUSA_REPETIDA = "Já existe um período com essa data de início.";
    private static final String NAO_EXISTE = "Esse período não existe mais.";

    @TestConfiguration(proxyBeanMethods = false)
    static class RelogioConfig {

        @Bean
        @Primary
        RelogioAjustavel relogioAjustavel() {
            return new RelogioAjustavel();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private PeriodoRepository repository;

    @Autowired
    private RelogioAjustavel relogio;

    @BeforeEach
    void prepararBancoERelogio() {
        // remove apenas os documentos, preservando o índice único
        mongoTemplate.remove(new Query(), Periodo.class);
        relogio.ajustar(AGORA);
    }

    @Test
    void cadastroDeDataFuturaIneditaEhSalvoEExibidoNaLista() throws Exception {
        cadastrar("2027-07-05")
                .andExpect(redirectedUrl("/"))
                .andExpect(flash().attribute("sucesso", "Período cadastrado."));

        assertThat(datasSalvas()).containsExactly(LocalDate.parse("2027-07-05"));
        abrirLista().andExpect(content().string(containsString("05/07/2027")));
    }

    @Test
    void listaMostraVariosPeriodosEmOrdemDeData() throws Exception {
        cadastrar("2028-01-10");
        cadastrar("2027-04-01");
        cadastrar("2027-09-20");

        abrirLista().andExpect(content().string(
                stringContainsInOrder("01/04/2027", "20/09/2027", "10/01/2028")));
    }

    @Test
    void amanhaEmSaoPauloEhAceitoMesmoQueEmUtcSejaHoje() throws Exception {
        cadastrar("2027-03-10").andExpect(redirectedUrl("/"));

        assertThat(datasSalvas()).containsExactly(LocalDate.parse("2027-03-10"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2027-03-09", "2027-03-08", "2020-01-01"})
    void hojeOuPassadoEhRecusadoNoCadastro(String data) throws Exception {
        cadastrar(data)
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString(RECUSA_NAO_FUTURA)));

        assertThat(datasSalvas()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2027-03-09", "2020-01-01"})
    void hojeOuPassadoEhRecusadoNaEdicao(String data) throws Exception {
        String id = salvar("2027-07-05");

        editar(id, data)
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString(RECUSA_NAO_FUTURA)));

        assertThat(datasSalvas()).containsExactly(LocalDate.parse("2027-07-05"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "abc", "05/07/2027", "2027-02-30", "2027-13-01", "2027-7-5",
            "+999999999-01-01", "2027-07-05T10:00"})
    void dataVaziaOuInvalidaEhRecusadaNoCadastroENaEdicao(String data) throws Exception {
        String id = salvar("2027-07-05");
        String mensagem = data.isBlank() ? "Informe a data de início." : "Data de início inválida.";

        cadastrar(data)
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString(mensagem)));
        editar(id, data)
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString(mensagem)));

        assertThat(datasSalvas()).containsExactly(LocalDate.parse("2027-07-05"));
    }

    @Test
    void requisicaoDiretaSemOCampoDeDataEhRecusada() throws Exception {
        String id = salvar("2027-07-05");

        mockMvc.perform(local(post("/periodos")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("Informe a data de início.")));
        mockMvc.perform(local(post("/periodos/{id}", id)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("Informe a data de início.")));

        assertThat(datasSalvas()).containsExactly(LocalDate.parse("2027-07-05"));
    }

    @Test
    void dataRepetidaEhRecusadaNoCadastro() throws Exception {
        salvar("2027-07-05");

        cadastrar("2027-07-05")
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString(RECUSA_REPETIDA)));

        assertThat(datasSalvas()).containsExactly(LocalDate.parse("2027-07-05"));
    }

    @Test
    void dataDeOutroPeriodoEhRecusadaNaEdicao() throws Exception {
        salvar("2027-07-05");
        String id = salvar("2027-08-02");

        editar(id, "2027-07-05")
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString(RECUSA_REPETIDA)));

        assertThat(datasSalvas())
                .containsExactly(LocalDate.parse("2027-07-05"), LocalDate.parse("2027-08-02"));
    }

    @Test
    void salvarAEdicaoSemMudarADataEhAceito() throws Exception {
        String id = salvar("2027-07-05");

        editar(id, "2027-07-05").andExpect(redirectedUrl("/"));

        assertThat(datasSalvas()).containsExactly(LocalDate.parse("2027-07-05"));
    }

    @Test
    void cadastrosSimultaneosDaMesmaDataGravamUmSo() throws Exception {
        List<Integer> respostas = aoMesmoTempo(8, i -> cadastrar("2027-07-05"));

        assertThat(respostas).containsOnlyOnce(302).filteredOn(codigo -> codigo == 422).hasSize(7);
        assertThat(datasSalvas()).containsExactly(LocalDate.parse("2027-07-05"));
    }

    @Test
    void edicoesSimultaneasParaAMesmaDataAlteramUmSo() throws Exception {
        List<String> ids = new ArrayList<>();
        for (int dia = 1; dia <= 8; dia++) {
            ids.add(salvar("2027-08-0" + dia));
        }

        List<Integer> respostas = aoMesmoTempo(8, i -> editar(ids.get(i), "2027-07-05"));

        assertThat(respostas).containsOnlyOnce(302).filteredOn(codigo -> codigo == 422).hasSize(7);
        assertThat(datasSalvas()).hasSize(8).containsOnlyOnce(LocalDate.parse("2027-07-05"));
    }

    @Test
    void periodoJaIniciadoContinuaListadoEPodeSerEditadoParaDataFutura() throws Exception {
        String id = salvar("2027-03-15");
        relogio.ajustar("2027-04-01T12:00:00Z");

        abrirLista().andExpect(content().string(containsString("15/03/2027")));
        mockMvc.perform(local(get("/periodos/{id}/editar", id)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"2027-03-15\"")));
        editar(id, "2027-05-03")
                .andExpect(redirectedUrl("/"))
                .andExpect(flash().attribute("sucesso", "Período atualizado."));

        assertThat(datasSalvas()).containsExactly(LocalDate.parse("2027-05-03"));
        assertThat(repository.findById(id)).isPresent();
    }

    @Test
    void periodoJaIniciadoPodeSerExcluido() throws Exception {
        String id = salvar("2027-03-15");
        relogio.ajustar("2027-04-01T12:00:00Z");

        excluir(id).andExpect(redirectedUrl("/"));

        assertThat(datasSalvas()).isEmpty();
    }

    @Test
    void excluirTiraDaListaSomenteOPeriodoEscolhido() throws Exception {
        String id = salvar("2027-07-05");
        salvar("2027-08-02");

        excluir(id)
                .andExpect(redirectedUrl("/"))
                .andExpect(flash().attribute("sucesso", "Período excluído."));

        abrirLista()
                .andExpect(content().string(not(containsString("05/07/2027"))))
                .andExpect(content().string(containsString("02/08/2027")));
    }

    @Test
    void editarOuExcluirRegistroRemovidoInformaQueNaoExisteENaoAlteraALista() throws Exception {
        salvar("2027-08-02");
        String removido = salvar("2027-07-05");
        repository.deleteById(removido);

        List<MockHttpServletRequestBuilder> requisicoes = List.of(
                get("/periodos/{id}/editar", removido),
                post("/periodos/{id}", removido).param("dataInicio", "2027-09-01"),
                post("/periodos/{id}", removido).param("dataInicio", "2027-08-02"),
                post("/periodos/{id}", removido).param("dataInicio", ""),
                post("/periodos/{id}/excluir", removido),
                post("/periodos/{id}/excluir", "id-que-nunca-existiu"));
        for (MockHttpServletRequestBuilder requisicao : requisicoes) {
            mockMvc.perform(local(requisicao))
                    .andExpect(redirectedUrl("/"))
                    .andExpect(flash().attribute("erro", NAO_EXISTE));
        }

        assertThat(datasSalvas()).containsExactly(LocalDate.parse("2027-08-02"));
        mockMvc.perform(local(get("/")).flashAttr("erro", NAO_EXISTE))
                .andExpect(content().string(containsString(NAO_EXISTE)));
    }

    @Test
    void alteracaoPorGetNaoEhAceita() throws Exception {
        String id = salvar("2027-07-05");

        mockMvc.perform(local(get("/periodos/{id}/excluir", id)))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(local(get("/periodos").param("dataInicio", "2027-09-01")))
                .andExpect(status().is4xxClientError());

        assertThat(datasSalvas()).containsExactly(LocalDate.parse("2027-07-05"));
    }

    @Test
    void primeirosCadastrosSimultaneosSemColecaoNemIndiceGravamUmSo() throws Exception {
        mongoTemplate.dropCollection(Periodo.class);

        List<Integer> respostas = aoMesmoTempo(8, i -> cadastrar("2027-07-05"));

        assertThat(respostas).containsOnlyOnce(302).filteredOn(codigo -> codigo == 422).hasSize(7);
        assertThat(datasSalvas()).containsExactly(LocalDate.parse("2027-07-05"));
    }

    @Test
    void bancoTemIndiceUnicoEGuardaADataSemDependerDoFusoDaMaquina() throws Exception {
        cadastrar("2027-07-05").andExpect(redirectedUrl("/"));

        assertThat(mongoTemplate.getCollection("periodos").listIndexes())
                .anySatisfy(indice -> {
                    assertThat(indice.get("key", Document.class)).containsOnlyKeys("dataInicio");
                    assertThat(indice.getBoolean("unique")).isTrue();
                });
        assertThat(mongoTemplate.getCollection("periodos").find().first().get("dataInicio"))
                .isEqualTo(Date.from(Instant.parse("2027-07-05T00:00:00Z")));
    }

    private String salvar(String data) {
        return repository.insert(new Periodo(null, LocalDate.parse(data))).id();
    }

    private List<LocalDate> datasSalvas() {
        return repository.findAllByOrderByDataInicioAsc().stream().map(Periodo::dataInicio).toList();
    }

    private ResultActions abrirLista() throws Exception {
        return mockMvc.perform(local(get("/"))).andExpect(status().isOk());
    }

    private ResultActions cadastrar(String data) throws Exception {
        return mockMvc.perform(local(post("/periodos").param("dataInicio", data)));
    }

    private ResultActions editar(String id, String data) throws Exception {
        return mockMvc.perform(local(post("/periodos/{id}", id).param("dataInicio", data)));
    }

    private ResultActions excluir(String id) throws Exception {
        return mockMvc.perform(local(post("/periodos/{id}/excluir", id)));
    }

    private static MockHttpServletRequestBuilder local(MockHttpServletRequestBuilder requisicao) {
        return requisicao.header("Host", "127.0.0.1:8080");
    }

    private interface Envio {
        ResultActions enviar(int indice) throws Exception;
    }

    private static List<Integer> aoMesmoTempo(int quantidade, Envio envio) throws Exception {
        CyclicBarrier largada = new CyclicBarrier(quantidade);
        try (var executor = Executors.newFixedThreadPool(quantidade)) {
            List<Future<Integer>> envios = new ArrayList<>();
            for (int i = 0; i < quantidade; i++) {
                int indice = i;
                envios.add(executor.submit(() -> {
                    largada.await(10, TimeUnit.SECONDS);
                    return envio.enviar(indice).andReturn().getResponse().getStatus();
                }));
            }
            List<Integer> respostas = new ArrayList<>();
            for (Future<Integer> futuro : envios) {
                respostas.add(futuro.get(30, TimeUnit.SECONDS));
            }
            return respostas;
        }
    }
}
