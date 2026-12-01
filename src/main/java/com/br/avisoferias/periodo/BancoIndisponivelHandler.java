package com.br.avisoferias.periodo;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

@Slf4j
@ControllerAdvice
public class BancoIndisponivelHandler {

    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public String bancoIndisponivel(DataAccessException e) {
        // Só o tipo do erro: a mensagem do driver pode expor detalhes da conexão.
        log.warn("Falha ao acessar o banco de dados: {}", e.getClass().getSimpleName());
        return "erro-banco";
    }
}
