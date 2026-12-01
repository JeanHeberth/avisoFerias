package com.br.avisoferias.inicio;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Porta local onde a aplicação procura o banco. Começa fechada (banco inacessível) e, ao ser
 * aberta, repassa as conexões ao MongoDB temporário, sem a aplicação reiniciar.
 */
class PortaDoBanco implements AutoCloseable {

    private final int numero;
    private final List<AutoCloseable> abertos = new CopyOnWriteArrayList<>();

    PortaDoBanco() {
        try (ServerSocket livre = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            numero = livre.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    int numero() {
        return numero;
    }

    void abrir(String host, int porta) throws IOException {
        ServerSocket servidor = new ServerSocket(numero, 50, InetAddress.getLoopbackAddress());
        abertos.add(servidor);
        Thread.ofVirtual().start(() -> {
            while (!servidor.isClosed()) {
                try {
                    Socket entrada = servidor.accept();
                    Socket saida = new Socket(host, porta);
                    abertos.add(entrada);
                    abertos.add(saida);
                    repassar(entrada, saida);
                    repassar(saida, entrada);
                } catch (IOException e) {
                    // porta fechada ao fim do teste
                }
            }
        });
    }

    private static void repassar(Socket de, Socket para) {
        Thread.ofVirtual().start(() -> {
            try (de; para) {
                de.getInputStream().transferTo(para.getOutputStream());
            } catch (IOException e) {
                // um dos lados encerrou a conexão
            }
        });
    }

    @Override
    public void close() throws Exception {
        for (AutoCloseable aberto : abertos) {
            aberto.close();
        }
    }
}
