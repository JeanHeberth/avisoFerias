package com.br.avisoferias.aviso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import jakarta.mail.MessagingException;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/** Erros difíceis de provocar com um servidor: na dúvida, o resultado é incerto. */
class ClassificacaoDaFalhaTests {

    static Stream<Arguments> erros() {
        var erroAoFechar = new MessagingException("ficticio");
        var erroNoEnvio = new MessagingException("ficticio");
        return Stream.of(
                Arguments.of(new MailParseException("ficticio"), ResultadoDoAviso.FALHA),
                Arguments.of(new MailPreparationException("ficticio"), ResultadoDoAviso.FALHA),
                // falha no envio seguida de falha ao fechar a conexão
                Arguments.of(new MailSendException("ficticio", erroAoFechar, Map.of("m", erroNoEnvio)),
                        ResultadoDoAviso.INCERTO),
                // falha ao fechar a conexão depois de um envio sem erro
                Arguments.of(new MailSendException("ficticio", erroAoFechar), ResultadoDoAviso.INCERTO),
                Arguments.of(new MailSendException(Map.of("m", erroNoEnvio)), ResultadoDoAviso.INCERTO),
                Arguments.of(new IllegalStateException("ficticio"), ResultadoDoAviso.INCERTO));
    }

    @ParameterizedTest
    @MethodSource("erros")
    void classificaOResultado(RuntimeException erro, ResultadoDoAviso esperado) {
        JavaMailSender remetente = mock(JavaMailSender.class);
        doThrow(erro).when(remetente).send(any(SimpleMailMessage.class));
        var envio = new EnvioDeEmail(remetente, "remetente@exemplo.invalid", "senha-ficticia",
                "destino@exemplo.invalid");

        assertThat(envio.enviar(LocalDate.parse("2999-10-25"), LocalDate.parse("2999-10-10")))
                .isEqualTo(esperado);
    }
}
