package com.br.avisoferias.aviso;

import java.time.Clock;
import java.time.LocalTime;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Dispara o envio diário, às 12h de São Paulo. O agendador é acionado a cada minuto e só age no
 * minuto das 12h. Um único agendamento por dia não serviria: o Spring o converte numa espera que
 * não avança enquanto o computador está suspenso, e o envio sairia horas depois do horário. Pelo
 * mesmo motivo, um acionamento fora das 12h não recupera o envio perdido.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class AgendamentoDoAviso {

    private static final LocalTime HORARIO = LocalTime.NOON;

    private final AvisoDiarioService service;
    private final Clock clock;

    public AgendamentoDoAviso(AvisoDiarioService service, Clock clock) {
        this.service = service;
        this.clock = clock;
    }

    @Scheduled(cron = "${aviso-ferias.aviso.cron:0 * * * * *}", zone = "America/Sao_Paulo")
    public void verificarHorario() {
        if (ehHoraDoAviso()) {
            service.enviarAvisosDeHoje();
        }
    }

    private boolean ehHoraDoAviso() {
        // a folga de 1s aceita um disparo ligeiramente adiantado
        LocalTime agora = LocalTime.now(clock.withZone(AvisoDiarioService.FUSO)).plusSeconds(1);
        return agora.getHour() == HORARIO.getHour() && agora.getMinute() == HORARIO.getMinute();
    }
}
