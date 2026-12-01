package com.br.avisoferias.aviso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

class AgendamentoDoAvisoTests {

    /** O horário e o que está devido são decididos pelo serviço, a cada verificação. */
    @Test
    void cadaDisparoVerificaOsAvisos() {
        AvisoDiarioService service = mock(AvisoDiarioService.class);
        AgendamentoDoAviso agendamento = new AgendamentoDoAviso(service);

        agendamento.verificarAvisos();
        agendamento.verificarAvisos();

        verify(service, times(2)).enviarAvisosDeHoje();
    }

    @Test
    void agendadorEhAcionadoACadaMinutoNoFusoDeSaoPaulo() throws NoSuchMethodException {
        Scheduled agendamento = AgendamentoDoAviso.class.getMethod("verificarAvisos")
                .getAnnotation(Scheduled.class);

        assertThat(agendamento.zone()).isEqualTo("America/Sao_Paulo");
        assertThat(agendamento.cron()).startsWith("${aviso-ferias.aviso.cron:").endsWith("}");
        String padrao = agendamento.cron().substring(agendamento.cron().indexOf(':') + 1,
                agendamento.cron().length() - 1);
        CronExpression cron = CronExpression.parse(padrao);
        ZonedDateTime meioDia = ZonedDateTime.of(2999, 10, 10, 12, 0, 0, 0, ZoneId.of(agendamento.zone()));
        assertThat(cron.next(meioDia.minusSeconds(30))).isEqualTo(meioDia);
        assertThat(cron.next(meioDia)).isEqualTo(meioDia.plusMinutes(1));
    }
}
