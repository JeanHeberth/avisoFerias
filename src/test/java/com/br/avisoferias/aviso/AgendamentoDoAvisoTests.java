package com.br.avisoferias.aviso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

class AgendamentoDoAvisoTests {

    @ParameterizedTest
    @CsvSource({
            // horários em UTC; São Paulo está 3 horas atrás
            "2999-10-10T15:00:00Z,     1",
            "2999-10-10T15:00:59.900Z, 0",
            "2999-10-10T15:00:30Z,     1",
            "2999-10-10T14:59:59.500Z, 1",
            "2999-10-10T14:59:00Z,     0",
            "2999-10-10T15:01:00Z,     0",
            "2999-10-10T12:00:00Z,     0",
            "2999-10-10T18:30:00Z,     0",
            "2999-10-10T03:00:00Z,     0"})
    void soEnviaNoMinutoDasDozeHorasDeSaoPaulo(String instante, int envios) {
        AvisoDiarioService service = mock(AvisoDiarioService.class);

        new AgendamentoDoAviso(service, Clock.fixed(Instant.parse(instante), ZoneOffset.UTC)).verificarHorario();

        verify(service, times(envios)).enviarAvisosDeHoje();
    }

    @Test
    void agendadorEhAcionadoACadaMinutoNoFusoDeSaoPaulo() throws NoSuchMethodException {
        Scheduled agendamento = AgendamentoDoAviso.class.getMethod("verificarHorario")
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
