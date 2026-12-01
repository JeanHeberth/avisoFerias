package com.br.avisoferias.aviso;

import com.br.avisoferias.periodo.PeriodoSalvo;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.stereotype.Component;

/**
 * Antecipa a verificação quando um período é salvo, para o aviso devido não esperar o próximo
 * minuto. Roda em segundo plano: a página não espera nem depende do e-mail.
 */
@Component
@EnableAsync
class EnvioAoSalvarPeriodo {

    private final AvisoDiarioService service;

    EnvioAoSalvarPeriodo(AvisoDiarioService service) {
        this.service = service;
    }

    @Async
    @EventListener(PeriodoSalvo.class)
    public void aoSalvar() {
        service.enviarAvisosDeHoje();
    }
}
