package com.br.avisoferias.periodo;

/** Cadastro ou edição recusados; a mensagem é exibida ao usuário. */
public class PeriodoRecusadoException extends RuntimeException {

    public PeriodoRecusadoException(String mensagem) {
        super(mensagem);
    }
}
