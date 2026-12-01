package com.br.avisoferias.aviso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import com.br.avisoferias.MongoTemporarioConfig;
import com.br.avisoferias.periodo.Periodo;
import com.br.avisoferias.periodo.PeriodoRepository;
import com.br.avisoferias.periodo.RelogioAjustavel;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Envio ao salvar, repetição de falhas e recuperação no mesmo dia. */
@SpringBootTest(properties = {
        "GMAIL_USUARIO=" + RecuperacaoDoAvisoTests.REMETENTE,
        "GMAIL_SENHA_APP=" + RecuperacaoDoAvisoTests.SENHA,
        "AVISO_EMAIL_DESTINO=" + RecuperacaoDoAvisoTests.DESTINO,
        // o servidor de teste não usa TLS
        "spring.mail.properties.mail.smtp.starttls.enable=false",
        "spring.mail.properties.mail.smtp.starttls.required=false"})
@AutoConfigureMockMvc
@Import({MongoTemporarioConfig.class, RecuperacaoDoAvisoTests.RelogioDeTeste.class})
@ExtendWith(OutputCaptureExtension.class)
class RecuperacaoDoAvisoTests {

    static final String REMETENTE = "remetente-ficticio@exemplo.invalid";
    static final String SENHA = "senha-ficticia-de-app";
    static final String DESTINO = "destino-ficticio@exemplo.invalid";

    private static final String HOJE = "2999-10-10";
    private static final String FERIAS = "2999-10-25";

    private static final GreenMail SMTP = iniciarSmtp();

    private static GreenMail iniciarSmtp() {
        GreenMail smtp = new GreenMail(new ServerSetup(0, "127.0.0.1", ServerSetup.PROTOCOL_SMTP));
        smtp.start();
        return smtp;
    }

    @DynamicPropertySource
    static void smtpLocal(DynamicPropertyRegistry registro) {
        registro.add("spring.mail.host", () -> "127.0.0.1");
        registro.add("spring.mail.port", () -> SMTP.getSmtp().getPort());
    }

    @AfterAll
    static void pararSmtp() {
        SMTP.stop();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RelogioDeTeste {

        @Bean
        @Primary
        RelogioAjustavel relogioAjustavel() {
            return new RelogioAjustavel();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PeriodoRepository periodos;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private RelogioAjustavel relogio;

    @Autowired
    private JavaMailSenderImpl remetenteDeEmail;

    @MockitoSpyBean
    private AvisoDiarioService service;

    @MockitoSpyBean
    private HistoricoDeAvisos historico;

    @BeforeEach
    void preparar() throws Exception {
        mongoTemplate.remove(new Query(), Periodo.class);
        mongoTemplate.dropCollection(Aviso.class);
        SMTP.purgeEmailFromAllMailboxes();
        SMTP.setUser(REMETENTE, REMETENTE, SENHA);
        // criado de antemão: ao criar um usuário na entrega, o GreenMail escreve o endereço no log
        SMTP.setUser(DESTINO, DESTINO, SENHA);
        usarSmtpQueAceita();
        // 13h em São Paulo
        relogio.ajustar(HOJE + "T16:00:00Z");
    }

    @ParameterizedTest
    @CsvSource({
            // horários em UTC; São Paulo está 3 horas atrás
            "2999-10-10T03:00:00Z,     0",
            "2999-10-10T12:00:00Z,     0",
            "2999-10-10T14:59:00Z,     0",
            "2999-10-10T14:59:59.500Z, 1",
            "2999-10-10T15:00:00Z,     1",
            "2999-10-10T15:01:00Z,     1",
            "2999-10-10T18:30:00Z,     1",
            "2999-10-11T02:59:00Z,     1",
            "2999-10-11T02:59:59.500Z, 0",
            "2999-10-11T03:00:00Z,     0"})
    void enviaSomenteDasDozeHorasAteOFimDoDiaDeSaoPaulo(String instante, int envios) {
        salvar(FERIAS);
        relogio.ajustar(instante);

        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).hasSize(envios);
        assertThat(avisos()).hasSize(envios);
    }

    @Test
    void cadastroDepoisDasDozeEnviaImediatamente() throws Exception {
        salvarPelaPaginaEEsperarAVerificacao(post("/periodos").param("dataInicio", FERIAS));

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
        assertThat(avisos()).extracting(Aviso::resultado).containsExactly(ResultadoDoAviso.ENVIADO);
    }

    @Test
    void edicaoQuePoeOPeriodoNaJanelaEnviaImediatamenteESomenteUmaVezNoDia() throws Exception {
        String id = salvar("2999-12-05");

        salvarPelaPaginaEEsperarAVerificacao(post("/periodos/{id}", id).param("dataInicio", FERIAS));
        salvarPelaPaginaEEsperarAVerificacao(post("/periodos/{id}", id).param("dataInicio", "2999-10-28"));
        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
        assertThat(avisos()).extracting(Aviso::dataInicio).containsExactly(LocalDate.parse(FERIAS));
    }

    @Test
    void cadastroAntesDasDozeSoEnviaAPartirDasDoze() throws Exception {
        relogio.ajustar(HOJE + "T13:00:00Z");

        salvarPelaPaginaEEsperarAVerificacao(post("/periodos").param("dataInicio", FERIAS));

        assertThat(SMTP.getReceivedMessages()).isEmpty();
        assertThat(avisos()).isEmpty();

        relogio.ajustar(HOJE + "T15:00:00Z");
        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
    }

    @Test
    void aPaginaRespondeSemEsperarOEnvioEConfirmaMesmoQueEleFalhe() throws Exception {
        // aceita a conexão e não responde: o envio fica parado até o teste encerrá-la
        try (ServerSocket mudo = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            remetenteDeEmail.setPort(mudo.getLocalPort());
            mudo.setSoTimeout(10_000);
            CountDownLatch verificado = observarAVerificacao();

            long inicio = System.nanoTime();
            mockMvc.perform(post("/periodos").param("dataInicio", FERIAS).header("Host", "localhost:8080"))
                    .andExpect(redirectedUrl("/"))
                    .andExpect(flash().attribute("sucesso", "Período cadastrado."));
            assertThat(System.nanoTime() - inicio).isLessThan(TimeUnit.SECONDS.toNanos(5));

            try (Socket conexao = mudo.accept()) {
                // o envio está em andamento
                assertThat(verificado.getCount()).isEqualTo(1);
                assertThat(avisos()).extracting(Aviso::resultado).containsExactly(ResultadoDoAviso.PENDENTE);
            }
            assertThat(verificado.await(15, TimeUnit.SECONDS)).isTrue();
        }
        assertThat(avisos()).extracting(Aviso::resultado).containsExactly(ResultadoDoAviso.FALHA);
    }

    @Test
    void cadastroRecusadoNaoDisparaVerificacao() throws Exception {
        salvar(FERIAS);

        mockMvc.perform(post("/periodos").param("dataInicio", FERIAS).header("Host", "localhost:8080"));

        assertThat(SMTP.waitForIncomingEmail(1_000, 1)).isFalse();
        assertThat(avisos()).isEmpty();
    }

    @Test
    void falhaEhRepetidaACadaQuinzeMinutosAteDarCerto() throws IOException {
        String id = salvar(FERIAS);
        remetenteDeEmail.setPort(portaFechada());
        service.enviarAvisosDeHoje();

        assertThat(avisos()).containsExactly(aviso(id, "T16:00:00Z", ResultadoDoAviso.FALHA, 1));

        as("T16:14:00Z");
        assertThat(avisos()).containsExactly(aviso(id, "T16:00:00Z", ResultadoDoAviso.FALHA, 1));

        as("T16:15:00Z");
        assertThat(avisos()).containsExactly(aviso(id, "T16:15:00Z", ResultadoDoAviso.FALHA, 2));

        // o intervalo conta desde a última tentativa
        usarSmtpQueAceita();
        as("T16:29:00Z");
        assertThat(SMTP.getReceivedMessages()).isEmpty();

        as("T16:30:00Z");
        as("T16:45:00Z");
        as("T20:00:00Z");

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
        assertThat(avisos()).containsExactly(aviso(id, "T16:30:00Z", ResultadoDoAviso.ENVIADO, 3));
    }

    @Test
    void disparoDoAgendadorQuinzeMinutosDepoisRepeteMesmoComAReservaGravadaInstantesDepois() throws IOException {
        salvar(FERIAS);
        remetenteDeEmail.setPort(portaFechada());
        as("T16:00:02Z");
        usarSmtpQueAceita();

        as("T16:15:00Z");

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
    }

    @Test
    void execucoesSimultaneasRepetemAFalhaUmaSoVez() throws Exception {
        salvar(FERIAS);
        remetenteDeEmail.setPort(portaFechada());
        service.enviarAvisosDeHoje();
        usarSmtpQueAceita();
        relogio.ajustar(HOJE + "T16:15:00Z");

        simultaneamente(8, i -> {
            service.enviarAvisosDeHoje();
            return null;
        });

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
        assertThat(avisos()).extracting(Aviso::resultado, Aviso::tentativas)
                .containsExactly(tuple(ResultadoDoAviso.ENVIADO, 2));
    }

    @Test
    void aRepeticaoUsaAContagemDoDiaDoEnvioEADataAtualDoPeriodo() throws Exception {
        String id = salvar(FERIAS);
        remetenteDeEmail.setPort(portaFechada());
        service.enviarAvisosDeHoje();
        periodos.save(new Periodo(id, LocalDate.parse("2999-10-28")));
        usarSmtpQueAceita();

        as("T16:15:00Z");

        MimeMessage[] recebidas = SMTP.getReceivedMessages();
        assertThat(recebidas).hasSize(1);
        assertThat((String) recebidas[0].getContent()).contains("28/10/2999", "faltam 18 dias");
        assertThat(avisos()).extracting(Aviso::dataInicio).containsExactly(LocalDate.parse("2999-10-28"));
    }

    @Test
    void noDiaSeguinteSaiSomenteOAvisoDoDiaAtual() throws Exception {
        String id = salvar(FERIAS);
        remetenteDeEmail.setPort(portaFechada());
        // 23h50 em São Paulo
        relogio.ajustar("2999-10-11T02:50:00Z");
        service.enviarAvisosDeHoje();
        List<Aviso> daVespera = avisos();
        usarSmtpQueAceita();

        // 00h05 e 11h59 do dia seguinte: o aviso da véspera não é repetido
        relogio.ajustar("2999-10-11T03:05:00Z");
        service.enviarAvisosDeHoje();
        relogio.ajustar("2999-10-11T14:59:00Z");
        service.enviarAvisosDeHoje();
        assertThat(SMTP.getReceivedMessages()).isEmpty();

        relogio.ajustar("2999-10-11T17:00:00Z");
        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
        assertThat((String) SMTP.getReceivedMessages()[0].getContent()).contains("faltam 14 dias");
        assertThat(avisos()).hasSize(2).containsAll(daVespera)
                .filteredOn(a -> a.periodoId().equals(id) && a.resultado() == ResultadoDoAviso.ENVIADO)
                .extracting(Aviso::dia).containsExactly(LocalDate.parse("2999-10-11"));
    }

    @Test
    void seODiaAcabaDuranteOsEnviosOsDemaisFicamParaODiaSeguinte() {
        String primeiro = salvar("2999-10-20");
        salvar(FERIAS);
        relogio.ajustar("2999-10-11T02:59:00Z");
        doAnswer(chamada -> {
            Object reservado = chamada.callRealMethod();
            relogio.ajustar("2999-10-11T03:00:30Z");
            return reservado;
        }).when(historico).reservar(any());

        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
        assertThat(avisos()).extracting(Aviso::periodoId).containsExactly(primeiro);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "MAIL | 451 tente mais tarde",
            "MAIL | 550 remetente recusado",
            "RCPT | 450 caixa ocupada",
            "RCPT | 550 destinatario recusado",
            "RCPT | 554 recusado",
            "DATA | 451 tente mais tarde",
            "DATA | 554 recusado",
            ".    | 421 encerrando",
            ".    | 452 sem espaco",
            ".    | 552 mensagem grande demais",
            ".    | 554 mensagem recusada"})
    void recusaComprovadaDoServidorEhFalhaERepetida(String etapa, String resposta, CapturedOutput saida)
            throws IOException {
        salvar(FERIAS);
        try (SmtpQueRecusa smtp = new SmtpQueRecusa(etapa, resposta + " " + DESTINO)) {
            remetenteDeEmail.setPort(smtp.porta());
            service.enviarAvisosDeHoje();
        }
        assertThat(avisos()).extracting(Aviso::resultado).containsExactly(ResultadoDoAviso.FALHA);
        usarSmtpQueAceita();

        as("T16:15:00Z");

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
        assertThat(avisos()).extracting(Aviso::resultado).containsExactly(ResultadoDoAviso.ENVIADO);
        assertThat(saida).contains("(FALHA): MailSendException").doesNotContain(DESTINO, REMETENTE, SENHA);
        assertThat(mongoTemplate.getCollection("avisos").find().first().toJson())
                .doesNotContain(DESTINO, REMETENTE, SENHA, "@");
    }

    /** Sem resposta, ou com uma que não seja 4xx ou 5xx, não há comprovação. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            ".    |",
            ".    | 299 resposta inesperada",
            ".    | resposta sem codigo",
            "MAIL |",
            "RCPT |",
            "DATA |"})
    void semComprovacaoDeRecusaEhIncertoENaoReenvia(String etapa, String resposta) throws IOException {
        salvar(FERIAS);
        try (SmtpQueRecusa smtp = new SmtpQueRecusa(etapa, resposta)) {
            remetenteDeEmail.setPort(smtp.porta());
            service.enviarAvisosDeHoje();
        }
        usarSmtpQueAceita();

        as("T16:15:00Z");

        assertThat(SMTP.getReceivedMessages()).isEmpty();
        assertThat(avisos()).extracting(Aviso::resultado).containsExactly(ResultadoDoAviso.INCERTO);
    }

    @ParameterizedTest
    @EnumSource(value = ResultadoDoAviso.class, names = {"ENVIADO", "INCERTO", "PENDENTE"})
    void resultadoEnviadoOuDesconhecidoNaoEhReenviadoNemParaAMesmaDataRecadastrada(ResultadoDoAviso resultado) {
        String id = salvar(FERIAS);
        registrar(id, resultado);

        as("T16:15:00Z");
        periodos.deleteById(id);
        salvar(FERIAS);
        as("T16:30:00Z");

        assertThat(SMTP.getReceivedMessages()).isEmpty();
        assertThat(avisos()).extracting(Aviso::periodoId, Aviso::resultado)
                .containsExactly(tuple(id, resultado));
    }

    @Test
    void mesmaDataRecadastradaDepoisDeFalhaPodeEnviar() {
        String antigo = salvar(FERIAS);
        registrar(antigo, ResultadoDoAviso.FALHA);
        periodos.deleteById(antigo);
        salvar(FERIAS);

        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
        assertThat(avisos()).extracting(Aviso::resultado)
                .containsExactlyInAnyOrder(ResultadoDoAviso.FALHA, ResultadoDoAviso.ENVIADO);
    }

    @Test
    void falhaNaoEhRepetidaSeOutroPeriodoJaOcupouAData() {
        // o período com falha passa a ter a data que outro, já excluído, recebeu hoje
        String excluido = salvar("2999-10-28");
        registrar(excluido, ResultadoDoAviso.ENVIADO, "2999-10-28");
        periodos.deleteById(excluido);
        String id = salvar(FERIAS);
        registrar(id, ResultadoDoAviso.FALHA);
        periodos.save(new Periodo(id, LocalDate.parse("2999-10-28")));

        as("T16:15:00Z");

        assertThat(SMTP.getReceivedMessages()).isEmpty();
        assertThat(avisos()).extracting(Aviso::resultado)
                .containsExactlyInAnyOrder(ResultadoDoAviso.ENVIADO, ResultadoDoAviso.FALHA);
    }

    @Test
    void reservasSimultaneasDePeriodosDiferentesComAMesmaDataTemUmaSoVencedora() throws Exception {
        // várias rodadas, inclusive a primeira, sem a coleção nem o índice
        for (int rodada = 0; rodada < 5; rodada++) {
            mongoTemplate.dropCollection(Aviso.class);
            List<Boolean> reservas = simultaneamente(8, i -> historico.reservar(Aviso.pendente(
                    "periodo-" + i, LocalDate.parse(HOJE), LocalDate.parse(FERIAS), relogio.instant())));

            assertThat(reservas).containsOnlyOnce(true);
            assertThat(avisos()).hasSize(1);
        }
    }

    @Test
    void retomadasSimultaneasDeFalhasComAMesmaDataTemUmaSoVencedora() throws Exception {
        for (int i = 0; i < 8; i++) {
            registrar("periodo-" + i, ResultadoDoAviso.FALHA);
        }
        relogio.ajustar(HOJE + "T16:15:00Z");

        List<Boolean> reservas = simultaneamente(8, i -> historico.reservar(Aviso.pendente(
                "periodo-" + i, LocalDate.parse(HOJE), LocalDate.parse(FERIAS), relogio.instant())));

        assertThat(reservas).containsOnlyOnce(true);
        assertThat(avisos()).filteredOn(a -> a.resultado() == ResultadoDoAviso.PENDENTE).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({"excluir", "2999-12-05", "2999-10-10"})
    void falhaDePeriodoExcluidoOuForaDaJanelaNaoEhRepetida(String mudanca) throws IOException {
        String id = salvar(FERIAS);
        remetenteDeEmail.setPort(portaFechada());
        service.enviarAvisosDeHoje();
        List<Aviso> antes = avisos();
        if ("excluir".equals(mudanca)) {
            periodos.deleteById(id);
        } else {
            periodos.save(new Periodo(id, LocalDate.parse(mudanca)));
        }
        usarSmtpQueAceita();

        as("T16:15:00Z");

        assertThat(SMTP.getReceivedMessages()).isEmpty();
        assertThat(avisos()).isEqualTo(antes);
    }

    /** Registros gravados antes de o histórico guardar a data de início e o número de tentativas. */
    @Test
    void registrosAntigosNaoImpedemNovosEnviosEAFalhaAntigaEhRepetida() {
        String enviado = salvar("2999-10-20");
        String outroEnviado = salvar("2999-10-22");
        String comFalha = salvar(FERIAS);
        registrarNoFormatoAntigo(enviado, "ENVIADO");
        registrarNoFormatoAntigo(outroEnviado, "ENVIADO");
        registrarNoFormatoAntigo(comFalha, "FALHA");
        salvar("2999-10-27");

        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).hasSize(2);
        assertThat(avisos()).hasSize(4).allMatch(a -> a.resultado() == ResultadoDoAviso.ENVIADO);
    }

    private void registrarNoFormatoAntigo(String periodoId, String resultado) {
        mongoTemplate.getCollection("avisos").insertOne(new Document("_id", periodoId + ":" + HOJE)
                .append("periodoId", periodoId)
                .append("dia", Date.from(Instant.parse(HOJE + "T00:00:00Z")))
                .append("horario", Date.from(Instant.parse(HOJE + "T15:00:00Z")))
                .append("resultado", resultado));
    }

    private void registrar(String periodoId, ResultadoDoAviso resultado) {
        registrar(periodoId, resultado, FERIAS);
    }

    private void registrar(String periodoId, ResultadoDoAviso resultado, String dataInicio) {
        Aviso aviso = Aviso.pendente(periodoId, LocalDate.parse(HOJE), LocalDate.parse(dataInicio),
                relogio.instant());
        mongoTemplate.insert(new Aviso(aviso.id(), periodoId, aviso.dia(), aviso.horario(), resultado,
                aviso.dataInicio(), 1));
    }

    private static Aviso aviso(String periodoId, String hora, ResultadoDoAviso resultado, int tentativas) {
        return new Aviso(periodoId + ":" + HOJE, periodoId, LocalDate.parse(HOJE), Instant.parse(HOJE + hora),
                resultado, LocalDate.parse(FERIAS), tentativas);
    }

    /** Verificação do agendador no horário de hoje, em UTC. */
    private void as(String hora) {
        relogio.ajustar(HOJE + hora);
        service.enviarAvisosDeHoje();
    }

    private void salvarPelaPaginaEEsperarAVerificacao(MockHttpServletRequestBuilder requisicao) throws Exception {
        CountDownLatch verificado = observarAVerificacao();
        mockMvc.perform(requisicao.header("Host", "localhost:8080")).andExpect(redirectedUrl("/"));
        assertThat(verificado.await(15, TimeUnit.SECONDS)).isTrue();
    }

    private CountDownLatch observarAVerificacao() {
        CountDownLatch verificado = new CountDownLatch(1);
        doAnswer(chamada -> {
            try {
                return chamada.callRealMethod();
            } finally {
                verificado.countDown();
            }
        }).when(service).enviarAvisosDeHoje();
        return verificado;
    }

    private interface Execucao<T> {
        T executar(int indice) throws Exception;
    }

    private static <T> List<T> simultaneamente(int quantidade, Execucao<T> execucao) throws Exception {
        CyclicBarrier largada = new CyclicBarrier(quantidade);
        List<T> resultados = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(quantidade)) {
            List<Future<T>> execucoes = new ArrayList<>();
            for (int i = 0; i < quantidade; i++) {
                int indice = i;
                execucoes.add(executor.submit(() -> {
                    largada.await(10, TimeUnit.SECONDS);
                    return execucao.executar(indice);
                }));
            }
            for (Future<T> futura : execucoes) {
                resultados.add(futura.get(60, TimeUnit.SECONDS));
            }
        }
        return resultados;
    }

    private void usarSmtpQueAceita() {
        remetenteDeEmail.setPort(SMTP.getSmtp().getPort());
        remetenteDeEmail.setPassword(SENHA);
    }

    private String salvar(String data) {
        return periodos.insert(new Periodo(null, LocalDate.parse(data))).id();
    }

    private List<Aviso> avisos() {
        return mongoTemplate.findAll(Aviso.class);
    }

    private static int portaFechada() throws IOException {
        try (ServerSocket livre = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            return livre.getLocalPort();
        }
    }
}
