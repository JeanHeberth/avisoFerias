package com.br.avisoferias.aviso;

import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Monta e envia o e-mail do aviso. As exceções de e-mail podem conter o endereço: nos logs entra
 * somente o tipo do erro.
 */
@Slf4j
@Component
public class EnvioDeEmail {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JavaMailSender remetenteDeEmail;
    private final String usuario;
    private final String destino;
    private final boolean configurado;

    public EnvioDeEmail(JavaMailSender remetenteDeEmail,
            @Value("${spring.mail.username:}") String usuario,
            @Value("${spring.mail.password:}") String senha,
            @Value("${aviso-ferias.email.destino:}") String destino) {
        this.remetenteDeEmail = remetenteDeEmail;
        this.usuario = usuario;
        this.destino = destino;

        List<String> ausentes = new ArrayList<>();
        if (usuario.isBlank()) {
            ausentes.add("GMAIL_USUARIO");
        }
        if (senha.isBlank()) {
            ausentes.add("GMAIL_SENHA_APP");
        }
        if (destino.isBlank()) {
            ausentes.add("AVISO_EMAIL_DESTINO");
        }
        this.configurado = ausentes.isEmpty();
        if (!configurado) {
            log.warn("Avisos por e-mail desativados. Variáveis de ambiente ausentes ou em branco: {}",
                    String.join(", ", ausentes));
        }
    }

    boolean configurado() {
        return configurado;
    }

    ResultadoDoAviso enviar(LocalDate dataInicio, LocalDate hoje) {
        try {
            remetenteDeEmail.send(mensagem(dataInicio, hoje));
            return ResultadoDoAviso.ENVIADO;
        } catch (RuntimeException e) {
            ResultadoDoAviso resultado = falhaCerta(e) ? ResultadoDoAviso.FALHA : ResultadoDoAviso.INCERTO;
            log.warn("Envio do aviso não concluído ({}): {}", resultado, e.getClass().getSimpleName());
            return resultado;
        }
    }

    private SimpleMailMessage mensagem(LocalDate dataInicio, LocalDate hoje) {
        long dias = ChronoUnit.DAYS.between(hoje, dataInicio);
        String contagem = dias == 1 ? "falta 1 dia" : "faltam " + dias + " dias";
        String data = DATA.format(dataInicio);

        SimpleMailMessage mensagem = new SimpleMailMessage();
        mensagem.setFrom(usuario);
        mensagem.setTo(destino);
        mensagem.setSubject("Aviso de férias: " + contagem);
        mensagem.setText("Para o início das suas férias, em " + data + ", " + contagem + ".");
        return mensagem;
    }

    /**
     * É certa a falha anterior à transmissão da mensagem e a recusa em que o servidor informa não
     * a ter aceitado; na dúvida, o resultado é incerto.
     */
    private static boolean falhaCerta(RuntimeException erro) {
        if (erro instanceof MailAuthenticationException || erro instanceof MailParseException
                || erro instanceof MailPreparationException) {
            return true;
        }
        // Quando a conexão falha, o JavaMailSenderImpl atribui a própria causa a cada mensagem. Nas
        // falhas ao fechar a conexão, depois da transmissão, isso não acontece. Já o erro do envio
        // de uma mensagem chega somente em getFailedMessages().
        return erro instanceof MailSendException falha
                && !falha.getFailedMessages().isEmpty()
                && falha.getFailedMessages().values().stream()
                        .allMatch(motivo -> motivo == falha.getCause() || recusaComprovada(motivo));
    }

    /**
     * Só vale uma resposta 4xx ou 5xx do servidor. Conforme o SMTPTransport, a resposta a MAIL,
     * DATA ou ao fim da mensagem chega numa SMTPSendFailedException, cujo código é -1 quando a
     * conexão cai sem resposta. A recusa de um destinatário (RCPT), anterior à transmissão, chega
     * numa SendFailedException que encadeia uma SMTPAddressFailedException.
     */
    private static boolean recusaComprovada(Exception motivo) {
        if (motivo instanceof SMTPSendFailedException recusa) {
            return codigoDeRecusa(recusa.getReturnCode());
        }
        if (motivo instanceof SendFailedException falha) {
            for (Exception proxima = falha.getNextException();
                    proxima instanceof MessagingException encadeada;
                    proxima = encadeada.getNextException()) {
                if (encadeada instanceof SMTPAddressFailedException destinatario
                        && codigoDeRecusa(destinatario.getReturnCode())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean codigoDeRecusa(int codigo) {
        return codigo >= 400 && codigo <= 599;
    }
}
