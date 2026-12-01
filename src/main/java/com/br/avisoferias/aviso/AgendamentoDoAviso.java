package com.br.avisoferias.aviso;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Verifica a cada minuto se há aviso a enviar; quem decide o que está devido é o
 * {@link AvisoDiarioService}. Um único agendamento por dia não serviria: o Spring o converte numa
 * espera que não avança enquanto o computador está suspenso. A verificação repetida também
 * recupera o aviso quando a aplicação inicia depois das 12h e repete os envios que falharam.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class AgendamentoDoAviso {

    private final AvisoDiarioService service;

    public AgendamentoDoAviso(AvisoDiarioService service) {
        this.service = service;
    }

    @Scheduled(cron = "${aviso-ferias.aviso.cron:0 * * * * *}", zone = "America/Sao_Paulo")
    public void verificarAvisos() {
        service.enviarAvisosDeHoje();
    }
}
