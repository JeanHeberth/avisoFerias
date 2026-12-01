package com.br.avisoferias.aviso;

public enum ResultadoDoAviso {

    /** Dia reservado, ainda sem resultado. Se a aplicação cair assim, vale como {@link #INCERTO}. */
    PENDENTE,

    ENVIADO,

    /** É certo que o provedor não recebeu ou não aceitou a mensagem; o envio pode ser repetido. */
    FALHA,

    /** Não há como saber se o provedor aceitou a mensagem; não pode ser reenviada. */
    INCERTO
}
