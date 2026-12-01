package com.br.avisoferias.aviso;

import com.br.avisoferias.periodo.Periodo;
import com.br.avisoferias.periodo.PeriodoRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AvisoDiarioService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final PeriodoRepository periodos;
    private final HistoricoDeAvisos historico;
    private final EnvioDeEmail envio;
    private final Clock clock;

    public AvisoDiarioService(PeriodoRepository periodos, HistoricoDeAvisos historico, EnvioDeEmail envio,
            Clock clock) {
        this.periodos = periodos;
        this.historico = historico;
        this.envio = envio;
        this.clock = clock;
    }

    /** Tenta uma vez o aviso de hoje de cada período na janela que ainda não teve tentativa no dia. */
    public void enviarAvisosDeHoje() {
        if (!envio.configurado()) {
            return;
        }
        LocalDate hoje = LocalDate.now(clock.withZone(FUSO));
        List<Periodo> cadastrados;
        try {
            cadastrados = periodos.findAllByOrderByDataInicioAsc();
        } catch (DataAccessException e) {
            // Só o tipo do erro: a mensagem do driver pode expor detalhes da conexão.
            log.warn("Avisos não enviados: falha ao consultar os períodos: {}", e.getClass().getSimpleName());
            return;
        }
        for (Periodo periodo : cadastrados) {
            if (naJanela(periodo.dataInicio(), hoje)) {
                try {
                    avisar(periodo.id(), hoje);
                } catch (RuntimeException e) {
                    // a falha de um período não impede os demais
                    log.warn("Falha ao processar o aviso de um período: {}", e.getClass().getSimpleName());
                }
            }
        }
    }

    /** Do dia 1º do mês de início até a véspera. Férias que começam no dia 1º não têm janela. */
    static boolean naJanela(LocalDate dataInicio, LocalDate hoje) {
        return !hoje.isBefore(dataInicio.withDayOfMonth(1)) && hoje.isBefore(dataInicio);
    }

    private void avisar(String periodoId, LocalDate hoje) {
        // Relê o período: os envios anteriores demoram, e ele pode ter sido excluído ou editado.
        Periodo atual = periodos.findById(periodoId).orElse(null);
        if (atual == null || !naJanela(atual.dataInicio(), hoje)) {
            return;
        }
        Aviso aviso = Aviso.pendente(periodoId, hoje, clock.instant());
        if (historico.reservar(aviso)) {
            historico.registrarResultado(aviso, envio.enviar(atual.dataInicio(), hoje));
        }
    }
}
