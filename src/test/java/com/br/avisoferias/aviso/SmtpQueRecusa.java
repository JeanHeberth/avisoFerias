package com.br.avisoferias.aviso;

import static java.nio.charset.StandardCharsets.US_ASCII;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * Servidor SMTP que aceita tudo, menos a etapa escolhida: MAIL, RCPT, DATA ou "." (fim da
 * mensagem). Sem resposta definida para a etapa, a conexão cai.
 */
class SmtpQueRecusa implements AutoCloseable {

    private final ServerSocket servidor;
    private final String etapa;
    private final String resposta;

    SmtpQueRecusa(String etapa, String resposta) throws IOException {
        this.etapa = etapa;
        this.resposta = resposta;
        servidor = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread.ofVirtual().start(() -> {
            while (!servidor.isClosed()) {
                try (Socket conexao = servidor.accept()) {
                    atender(conexao);
                } catch (IOException e) {
                    // servidor fechado ao fim do teste ou conexão encerrada pelo cliente
                }
            }
        });
    }

    int porta() {
        return servidor.getLocalPort();
    }

    private void atender(Socket conexao) throws IOException {
        var entrada = new BufferedReader(new InputStreamReader(conexao.getInputStream(), US_ASCII));
        OutputStream saida = conexao.getOutputStream();
        responder(saida, "220 teste");
        String linha;
        while ((linha = entrada.readLine()) != null) {
            String comando = linha.split("[ :]", 2)[0];
            if (comando.equals("EHLO")) {
                responder(saida, "250-teste\r\n250 AUTH PLAIN");
            } else if (comando.equals("AUTH")) {
                responder(saida, "235 ok");
            } else if (comando.equals("QUIT")) {
                responder(saida, "221 ate logo");
                return;
            } else if (comando.equals(etapa) && !etapa.equals(".")) {
                if (resposta == null) {
                    return;
                }
                responder(saida, resposta);
            } else if (comando.equals("DATA")) {
                responder(saida, "354 envie");
                while ((linha = entrada.readLine()) != null && !linha.equals(".")) {
                    // conteúdo da mensagem
                }
                if (etapa.equals(".") && resposta == null) {
                    return;
                }
                responder(saida, etapa.equals(".") ? resposta : "250 ok");
            } else {
                responder(saida, "250 ok");
            }
        }
    }

    private static void responder(OutputStream saida, String resposta) throws IOException {
        saida.write((resposta + "\r\n").getBytes(US_ASCII));
        saida.flush();
    }

    @Override
    public void close() throws IOException {
        servidor.close();
    }
}
