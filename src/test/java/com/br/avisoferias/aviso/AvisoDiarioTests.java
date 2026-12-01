package com.br.avisoferias.aviso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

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
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest(properties = {
        "GMAIL_USUARIO=" + AvisoDiarioTests.REMETENTE,
        "GMAIL_SENHA_APP=" + AvisoDiarioTests.SENHA,
        "AVISO_EMAIL_DESTINO=" + AvisoDiarioTests.DESTINO,
        // o servidor de teste não usa TLS
        "spring.mail.properties.mail.smtp.starttls.enable=false",
        "spring.mail.properties.mail.smtp.starttls.required=false"})
@Import({MongoTemporarioConfig.class, AvisoDiarioTests.RelogioDeTeste.class})
@ExtendWith(OutputCaptureExtension.class)
class AvisoDiarioTests {

    static final String REMETENTE = "remetente-ficticio@exemplo.invalid";
    static final String SENHA = "senha-ficticia-de-app";
    static final String DESTINO = "destino-ficticio@exemplo.invalid";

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
    private AvisoDiarioService service;

    @Autowired
    private PeriodoRepository periodos;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private RelogioAjustavel relogio;

    @Autowired
    private JavaMailSenderImpl remetenteDeEmail;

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
        remetenteDeEmail.setPort(SMTP.getSmtp().getPort());
        remetenteDeEmail.setPassword(SENHA);
        meioDiaEm("2999-10-10");
    }

    @ParameterizedTest
    @CsvSource({
            "2999-10-01, 2999-10-25, faltam 24 dias",
            "2999-10-24, 2999-10-25, falta 1 dia",
            "2999-10-30, 2999-10-31, falta 1 dia",
            "2999-10-02, 2999-10-31, faltam 29 dias"})
    void naJanelaEnviaUmEmailComContagemEDataERegistraEnviado(String hoje, String inicio, String contagem)
            throws Exception {
        meioDiaEm(hoje);
        String id = salvar(inicio);

        service.enviarAvisosDeHoje();

        MimeMessage[] recebidas = SMTP.getReceivedMessages();
        assertThat(recebidas).hasSize(1);
        String data = LocalDate.parse(inicio).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        assertThat((String) recebidas[0].getContent()).contains(contagem, data);
        assertThat(recebidas[0].getSubject()).isEqualTo("Aviso de férias: " + contagem);
        assertThat(Arrays.stream(recebidas[0].getAllRecipients()).map(Object::toString)).containsExactly(DESTINO);
        assertThat(recebidas[0].getFrom()[0]).hasToString(REMETENTE);
        assertThat(avisos()).containsExactly(new Aviso(id + ":" + hoje, id, LocalDate.parse(hoje),
                Instant.parse(hoje + "T15:00:00Z"), ResultadoDoAviso.ENVIADO, LocalDate.parse(inicio), 1));
    }

    @ParameterizedTest
    @CsvSource({
            "2999-09-30, 2999-10-25",
            "2999-10-25, 2999-10-25",
            "2999-10-26, 2999-10-25",
            "2999-11-05, 2999-10-25",
            "2999-09-30, 2999-10-01",
            "2999-10-01, 2999-10-01",
            "2999-10-02, 2999-10-01"})
    void foraDaJanelaOuComInicioNoDiaPrimeiroNadaEhEnviado(String hoje, String inicio) {
        meioDiaEm(hoje);
        salvar(inicio);

        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).isEmpty();
        assertThat(avisos()).isEmpty();
    }

    @Test
    void oDiaEhODeSaoPauloENaoODeUtc() throws Exception {
        // 22h de 30/09 em São Paulo, quando em UTC já é 01/10
        relogio.ajustar("2999-10-01T01:00:00Z");
        salvar("2999-10-25");

        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).isEmpty();
    }

    @Test
    void cadaPeriodoNaJanelaGeraOProprioEmail() {
        salvar("2999-10-20");
        salvar("2999-10-25");
        salvar("2999-12-05");

        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).hasSize(2);
        assertThat(avisos()).hasSize(2).allMatch(a -> a.resultado() == ResultadoDoAviso.ENVIADO);
    }

    @Test
    void execucaoRepetidaOuDataEditadaNaoEnviaDeNovoNoMesmoDia() {
        String id = salvar("2999-10-25");

        service.enviarAvisosDeHoje();
        service.enviarAvisosDeHoje();
        periodos.save(new Periodo(id, LocalDate.parse("2999-10-28")));
        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
        assertThat(avisos()).hasSize(1);

        meioDiaEm("2999-10-11");
        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).hasSize(2);
        assertThat(avisos()).hasSize(2);
    }

    @Test
    void execucoesSimultaneasEnviamUmSo() throws Exception {
        salvar("2999-10-25");
        int quantidade = 8;
        CyclicBarrier largada = new CyclicBarrier(quantidade);

        try (var executor = Executors.newFixedThreadPool(quantidade)) {
            List<Future<?>> execucoes = new ArrayList<>();
            for (int i = 0; i < quantidade; i++) {
                execucoes.add(executor.submit(() -> {
                    largada.await(10, TimeUnit.SECONDS);
                    service.enviarAvisosDeHoje();
                    return null;
                }));
            }
            for (Future<?> execucao : execucoes) {
                execucao.get(60, TimeUnit.SECONDS);
            }
        }

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
        assertThat(avisos()).extracting(Aviso::resultado).containsExactly(ResultadoDoAviso.ENVIADO);
    }

    @Test
    void periodoExcluidoAntesDoEnvioNaoGeraAviso() {
        periodos.deleteById(salvar("2999-10-25"));

        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).isEmpty();
        assertThat(avisos()).isEmpty();
    }

    @Test
    void periodoExcluidoDuranteOsEnviosNaoGeraAviso() {
        String primeiro = salvar("2999-10-20");
        String excluido = salvar("2999-10-25");
        doAnswer(chamada -> {
            periodos.deleteById(excluido);
            return chamada.callRealMethod();
        }).when(historico).reservar(any());

        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).hasSize(1);
        assertThat(avisos()).extracting(Aviso::periodoId).containsExactly(primeiro);
    }

    @Test
    void falhaDeAutenticacaoEhRegistradaComoFalhaEOsDemaisPeriodosSeguem(CapturedOutput saida) {
        salvar("2999-10-20");
        salvar("2999-10-25");
        remetenteDeEmail.setPassword("outra-senha-ficticia");

        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).isEmpty();
        assertThat(avisos()).extracting(Aviso::resultado)
                .containsExactly(ResultadoDoAviso.FALHA, ResultadoDoAviso.FALHA);
        assertThat(saida).contains("(FALHA): MailAuthenticationException")
                .doesNotContain(DESTINO, REMETENTE, SENHA, "outra-senha-ficticia");
    }

    @Test
    void conexaoRecusadaEhFalhaENaoHaNovaTentativaImediata(CapturedOutput saida) throws IOException {
        salvar("2999-10-20");
        salvar("2999-10-25");
        remetenteDeEmail.setPort(portaFechada());

        service.enviarAvisosDeHoje();
        remetenteDeEmail.setPort(SMTP.getSmtp().getPort());
        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).isEmpty();
        assertThat(avisos()).extracting(Aviso::resultado)
                .containsExactly(ResultadoDoAviso.FALHA, ResultadoDoAviso.FALHA);
        assertThat(saida).contains("(FALHA): MailSendException").doesNotContain(DESTINO, REMETENTE, SENHA);
    }

    @Test
    void quedaDepoisDaTransmissaoEhIncertaENaoReenvia(CapturedOutput saida) throws IOException {
        salvar("2999-10-25");
        try (SmtpQueDerruba smtp = new SmtpQueDerruba()) {
            remetenteDeEmail.setPort(smtp.porta());

            service.enviarAvisosDeHoje();
            service.enviarAvisosDeHoje();

            assertThat(smtp.mensagensRecebidas()).isEqualTo(1);
        }
        assertThat(avisos()).extracting(Aviso::resultado).containsExactly(ResultadoDoAviso.INCERTO);
        assertThat(saida).contains("(INCERTO): MailSendException").doesNotContain(DESTINO, REMETENTE, SENHA);
    }

    @Test
    void historicoGuardaSomenteOsDadosDoAvisoSemEnderecos(CapturedOutput saida) {
        salvar("2999-10-25");

        service.enviarAvisosDeHoje();

        Document registro = mongoTemplate.getCollection("avisos").find().first();
        assertThat(registro).containsOnlyKeys(
                "_id", "periodoId", "dia", "horario", "resultado", "dataInicio", "tentativas", "_class");
        assertThat(registro.toJson()).doesNotContain(DESTINO, REMETENTE, SENHA, "@");
        assertThat(saida).doesNotContain(DESTINO, REMETENTE, SENHA);
    }

    @Test
    void semConseguirGravarAReservaNadaEhEnviado(CapturedOutput saida) {
        salvar("2999-10-20");
        salvar("2999-10-25");
        // o banco passa a recusar qualquer gravação no histórico
        recusarNoHistorico(new Document("campoInexistente", new Document("$exists", true)));

        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).isEmpty();
        assertThat(avisos()).isEmpty();
        assertThat(saida).containsPattern("(?s)Falha ao processar o aviso.*Falha ao processar o aviso");
    }

    @Test
    void semConseguirGravarOResultadoAReservaFicaPendenteENaoReenvia() {
        salvar("2999-10-20");
        salvar("2999-10-25");
        recusarNoHistorico(new Document("resultado", "PENDENTE"));

        service.enviarAvisosDeHoje();
        service.enviarAvisosDeHoje();

        assertThat(SMTP.getReceivedMessages()).hasSize(2);
        assertThat(avisos()).extracting(Aviso::resultado)
                .containsExactly(ResultadoDoAviso.PENDENTE, ResultadoDoAviso.PENDENTE);
    }

    private void recusarNoHistorico(Document validador) {
        mongoTemplate.getDb().createCollection("avisos");
        mongoTemplate.getDb().runCommand(new Document("collMod", "avisos").append("validator", validador));
    }

    private void meioDiaEm(String dia) {
        // 15h em UTC é meio-dia em São Paulo
        relogio.ajustar(dia + "T15:00:00Z");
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
