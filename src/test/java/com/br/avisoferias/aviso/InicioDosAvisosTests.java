package com.br.avisoferias.aviso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.br.avisoferias.AvisoFeriasApplication;
import com.br.avisoferias.MongoTemporarioConfig;
import com.br.avisoferias.periodo.Periodo;
import com.br.avisoferias.periodo.PeriodoRepository;
import com.br.avisoferias.periodo.RelogioAjustavel;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

/** Aplicação inteira, iniciada com diferentes configurações. */
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class InicioDosAvisosTests {

    private static final String REMETENTE = "remetente-ficticio@exemplo.invalid";
    private static final String SENHA = "senha-ficticia-de-app";
    private static final String DESTINO = "destino-ficticio@exemplo.invalid";
    private static final String DESATIVADOS =
            "Avisos por e-mail desativados. Variáveis de ambiente ausentes ou em branco: ";

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer(MongoTemporarioConfig.IMAGEM);

    private static final GreenMail SMTP =
            new GreenMail(new ServerSetup(0, "127.0.0.1", ServerSetup.PROTOCOL_SMTP));

    private final RelogioAjustavel relogio = new RelogioAjustavel();

    @BeforeAll
    static void iniciarSmtp() {
        SMTP.start();
        SMTP.setUser(REMETENTE, REMETENTE, SENHA);
        // criado de antemão: ao criar um usuário na entrega, o GreenMail escreve o endereço no log
        SMTP.setUser(DESTINO, DESTINO, SENHA);
    }

    @AfterAll
    static void pararSmtp() {
        SMTP.stop();
    }

    @BeforeEach
    void preparar() throws Exception {
        SMTP.purgeEmailFromAllMailboxes();
        // meio-dia em São Paulo
        relogio.ajustar("2999-10-10T15:00:00Z");
    }

    /** "-" deixa a variável ausente; as demais colunas são o valor usado. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', ignoreLeadingAndTrailingWhitespace = false, value = {
            "-|presente|presente|GMAIL_USUARIO",
            "presente|-|presente|GMAIL_SENHA_APP",
            "presente|presente|-|AVISO_EMAIL_DESTINO",
            "'   '|presente|presente|GMAIL_USUARIO",
            "presente|''|presente|GMAIL_SENHA_APP",
            "presente|presente|'  '|AVISO_EMAIL_DESTINO",
            "-|-|-|GMAIL_USUARIO, GMAIL_SENHA_APP, AVISO_EMAIL_DESTINO"})
    void semConfiguracaoCompletaAPaginaFuncionaENadaEhEnviadoNemRegistrado(
            String usuario, String senha, String destino, String ausentes, CapturedOutput saida) throws Exception {
        Map<String, String> variaveis = new LinkedHashMap<>();
        incluir(variaveis, "GMAIL_USUARIO", usuario, REMETENTE);
        incluir(variaveis, "GMAIL_SENHA_APP", senha, SENHA);
        incluir(variaveis, "AVISO_EMAIL_DESTINO", destino, DESTINO);

        try (ConfigurableApplicationContext aplicacao = iniciar(MONGO.getReplicaSetUrl("avisoFerias"), variaveis)) {
            prepararUmPeriodoNaJanela(aplicacao);

            aplicacao.getBean(AvisoDiarioService.class).enviarAvisosDeHoje();

            assertThat(abrirPagina(aplicacao).statusCode()).isEqualTo(200);
            assertThat(SMTP.getReceivedMessages()).isEmpty();
            assertThat(aplicacao.getBean(MongoTemplate.class).findAll(Aviso.class)).isEmpty();
        }
        assertThat(saida.getAll().lines().filter(linha -> linha.contains(DESATIVADOS)))
                .singleElement().asString().endsWith(DESATIVADOS + ausentes);
        assertThat(saida).doesNotContain(REMETENTE, SENHA, DESTINO);
    }

    @Test
    void aposReiniciarOPeriodoJaAvisadoNaoRecebeOutroEmail() {
        try (ConfigurableApplicationContext aplicacao = iniciar(MONGO.getReplicaSetUrl("avisoFerias"), completas())) {
            prepararUmPeriodoNaJanela(aplicacao);
            aplicacao.getBean(AvisoDiarioService.class).enviarAvisosDeHoje();
        }

        try (ConfigurableApplicationContext aplicacao = iniciar(MONGO.getReplicaSetUrl("avisoFerias"), completas())) {
            aplicacao.getBean(AvisoDiarioService.class).enviarAvisosDeHoje();

            assertThat(aplicacao.getBean(MongoTemplate.class).findAll(Aviso.class))
                    .extracting(Aviso::resultado).containsExactly(ResultadoDoAviso.ENVIADO);
        }
        assertThat(SMTP.getReceivedMessages()).hasSize(1);
    }

    @Test
    void aoIniciarDepoisDasDozeComOAgendamentoLigadoOAvisoSaiSemChamadaDireta() {
        Map<String, String> variaveis = completas();
        try (ConfigurableApplicationContext aplicacao = iniciar(MONGO.getReplicaSetUrl("avisoFerias"), variaveis)) {
            prepararUmPeriodoNaJanela(aplicacao);
        }
        variaveis.put("aviso-ferias.aviso.cron", "* * * * * *");
        // 18h30 em São Paulo
        relogio.ajustar("2999-10-10T21:30:00Z");

        try (ConfigurableApplicationContext aplicacao = iniciar(MONGO.getReplicaSetUrl("avisoFerias"), variaveis)) {
            assertThat(SMTP.waitForIncomingEmail(15_000, 1)).isTrue();
            // novos disparos no mesmo dia não repetem o envio
            assertThat(SMTP.waitForIncomingEmail(2_500, 2)).isFalse();
        }
    }

    /** Como no retorno de uma suspensão: a aplicação já está aberta e o horário salta. */
    @Test
    void quandoORelogioSaltaParaDepoisDasDozeOAvisoSaiNoDisparoSeguinte() {
        // 9h em São Paulo
        relogio.ajustar("2999-10-10T12:00:00Z");
        Map<String, String> variaveis = completas();
        variaveis.put("aviso-ferias.aviso.cron", "* * * * * *");

        try (ConfigurableApplicationContext aplicacao = iniciar(MONGO.getReplicaSetUrl("avisoFerias"), variaveis)) {
            prepararUmPeriodoNaJanela(aplicacao);
            assertThat(SMTP.waitForIncomingEmail(2_500, 1)).isFalse();

            relogio.ajustar("2999-10-10T19:00:00Z");

            assertThat(SMTP.waitForIncomingEmail(15_000, 1)).isTrue();
        }
    }

    @Test
    void quandoOBancoVoltaNoMesmoDiaOAvisoEhEnviado() {
        try (ConfigurableApplicationContext aplicacao = iniciar(MONGO.getReplicaSetUrl("avisoFerias"), completas())) {
            prepararUmPeriodoNaJanela(aplicacao);
            AvisoDiarioService service = aplicacao.getBean(AvisoDiarioService.class);

            MONGO.getDockerClient().pauseContainerCmd(MONGO.getContainerId()).exec();
            try {
                service.enviarAvisosDeHoje();
                assertThat(SMTP.getReceivedMessages()).isEmpty();
            } finally {
                MONGO.getDockerClient().unpauseContainerCmd(MONGO.getContainerId()).exec();
            }
            relogio.ajustar("2999-10-10T15:01:00Z");
            service.enviarAvisosDeHoje();

            assertThat(SMTP.getReceivedMessages()).hasSize(1);
        }
    }

    @Test
    void comOBancoIndisponivelNadaEhEnviadoEAAplicacaoSegueAtiva(CapturedOutput saida) throws Exception {
        // porta 1: nada escuta nela
        try (ConfigurableApplicationContext aplicacao =
                iniciar("mongodb://127.0.0.1:1/avisoFerias", completas())) {
            AvisoDiarioService service = aplicacao.getBean(AvisoDiarioService.class);

            assertThatCode(service::enviarAvisosDeHoje).doesNotThrowAnyException();

            assertThat(aplicacao.isRunning()).isTrue();
            assertThat(abrirPagina(aplicacao).statusCode()).isEqualTo(503);
            assertThat(SMTP.getReceivedMessages()).isEmpty();
        }
        assertThat(saida).contains("Avisos não enviados: falha ao consultar os períodos")
                .doesNotContain(REMETENTE, SENHA, DESTINO);
    }

    private static void incluir(Map<String, String> variaveis, String nome, String coluna, String valor) {
        if (!"-".equals(coluna)) {
            variaveis.put(nome, "presente".equals(coluna) ? valor : coluna.replace("'", ""));
        }
    }

    private static Map<String, String> completas() {
        return new LinkedHashMap<>(Map.of(
                "GMAIL_USUARIO", REMETENTE, "GMAIL_SENHA_APP", SENHA, "AVISO_EMAIL_DESTINO", DESTINO));
    }

    private ConfigurableApplicationContext iniciar(String uriDoBanco, Map<String, String> variaveis) {
        List<String> argumentos = new ArrayList<>(List.of(
                "--spring.mongodb.uri=" + uriDoBanco,
                "--aviso-ferias.mongodb.limite-de-espera=1s",
                "--server.port=0",
                "--spring.mail.host=127.0.0.1",
                "--spring.mail.port=" + SMTP.getSmtp().getPort(),
                // o servidor de teste não usa TLS
                "--spring.mail.properties.mail.smtp.starttls.enable=false",
                "--spring.mail.properties.mail.smtp.starttls.required=false"));
        variaveis.forEach((nome, valor) -> argumentos.add("--" + nome + "=" + valor));
        ApplicationContextInitializer<GenericApplicationContext> relogioDeTeste = contexto -> contexto
                .registerBean("relogioDeTeste", RelogioAjustavel.class, () -> relogio,
                        definicao -> definicao.setPrimary(true));
        return new SpringApplicationBuilder(AvisoFeriasApplication.class)
                .initializers(relogioDeTeste)
                .run(argumentos.toArray(String[]::new));
    }

    private static void prepararUmPeriodoNaJanela(ConfigurableApplicationContext aplicacao) {
        MongoTemplate mongoTemplate = aplicacao.getBean(MongoTemplate.class);
        mongoTemplate.remove(new Query(), Periodo.class);
        mongoTemplate.remove(new Query(), Aviso.class);
        aplicacao.getBean(PeriodoRepository.class).insert(new Periodo(null, LocalDate.parse("2999-10-25")));
    }

    private static HttpResponse<String> abrirPagina(ConfigurableApplicationContext aplicacao)
            throws IOException, InterruptedException {
        String porta = aplicacao.getEnvironment().getProperty("local.server.port");
        try (HttpClient cliente = HttpClient.newHttpClient()) {
            return cliente.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/")).build(),
                    HttpResponse.BodyHandlers.ofString());
        }
    }
}
