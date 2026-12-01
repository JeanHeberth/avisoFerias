package com.br.avisoferias.aviso;

import com.br.avisoferias.periodo.Periodo;
import com.br.avisoferias.periodo.PeriodoRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AvisoDiarioService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private static final LocalTime HORARIO = LocalTime.NOON;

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

    /**
     * Envia o que estiver devido: a partir das 12h e até o fim do dia, o aviso de cada período na
     * janela que ainda não teve tentativa no dia, ou cuja {@code FALHA} já pode ser repetida.
     * Pode ser chamado a qualquer momento e por execuções simultâneas.
     */
    public void enviarAvisosDeHoje() {
        if (!envio.configurado()) {
            return;
        }
        Instant agora = clock.instant();
        if (!aPartirDoHorario(agora)) {
            return;
        }
        LocalDate hoje = dia(agora);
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
                    avisar(periodo.id());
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

    private void avisar(String periodoId) {
        // Relê o período: os envios anteriores demoram, e ele pode ter sido excluído ou editado.
        Periodo atual = periodos.findById(periodoId).orElse(null);
        // Pelo mesmo motivo, o horário é lido de novo: o dia pode ter acabado.
        Instant agora = clock.instant();
        LocalDate hoje = dia(agora);
        if (atual == null || !aPartirDoHorario(agora) || !naJanela(atual.dataInicio(), hoje)) {
            return;
        }
        Aviso aviso = Aviso.pendente(periodoId, hoje, atual.dataInicio(), agora);
        if (historico.reservar(aviso)) {
            historico.registrarResultado(aviso, envio.enviar(atual.dataInicio(), hoje));
        }
    }

    private static boolean aPartirDoHorario(Instant instante) {
        // a folga de 1s aceita um disparo ligeiramente adiantado
        return !LocalTime.ofInstant(instante.plusSeconds(1), FUSO).isBefore(HORARIO);
    }

    private static LocalDate dia(Instant instante) {
        return LocalDate.ofInstant(instante, FUSO);
    }
}
