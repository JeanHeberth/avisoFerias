package com.br.avisoferias.inicio;

import com.mongodb.event.CommandListener;
import com.mongodb.event.CommandStartedEvent;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/** Registra, na ordem, os comandos de índice e de gravação que a aplicação envia ao banco. */
class ComandosEnviados implements CommandListener {

    private static final Set<String> OBSERVADOS = Set.of("createIndexes", "insert", "update");

    private final List<String> nomes = new CopyOnWriteArrayList<>();

    @Override
    public void commandStarted(CommandStartedEvent evento) {
        if (OBSERVADOS.contains(evento.getCommandName())) {
            nomes.add(evento.getCommandName());
        }
    }

    List<String> nomes() {
        return List.copyOf(nomes);
    }

    void limpar() {
        nomes.clear();
    }
}
