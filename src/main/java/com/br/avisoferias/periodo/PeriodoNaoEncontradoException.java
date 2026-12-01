package com.br.avisoferias.periodo;

public class PeriodoNaoEncontradoException extends RuntimeException {

    public PeriodoNaoEncontradoException() {
        super("Esse período não existe mais.");
    }
}
