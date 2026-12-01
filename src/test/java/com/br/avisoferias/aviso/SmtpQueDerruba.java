package com.br.avisoferias.aviso;

import static java.nio.charset.StandardCharsets.US_ASCII;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicInteger;

/** Servidor SMTP que recebe a mensagem inteira e cai sem responder se a aceitou. */
class SmtpQueDerruba implements AutoCloseable {

    private final ServerSocket servidor;
    private final AtomicInteger mensagensRecebidas = new AtomicInteger();

    SmtpQueDerruba() throws IOException {
        servidor = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread.ofVirtual().start(() -> {
            while (!servidor.isClosed()) {
                try (Socket conexao = servidor.accept()) {
                    atender(conexao);
                } catch (IOException e) {
                    // servidor fechado ao fim do teste
                }
            }
        });
    }

    int porta() {
        return servidor.getLocalPort();
    }

    int mensagensRecebidas() {
        return mensagensRecebidas.get();
    }

    private void atender(Socket conexao) throws IOException {
        var entrada = new BufferedReader(new InputStreamReader(conexao.getInputStream(), US_ASCII));
        OutputStream saida = conexao.getOutputStream();
        responder(saida, "220 teste");
        String linha;
        while ((linha = entrada.readLine()) != null) {
            if (linha.startsWith("EHLO")) {
                responder(saida, "250-teste\r\n250 AUTH PLAIN");
            } else if (linha.startsWith("AUTH")) {
                responder(saida, "235 ok");
            } else if (linha.equals("DATA")) {
                responder(saida, "354 envie");
                while ((linha = entrada.readLine()) != null && !linha.equals(".")) {
                    // conteúdo da mensagem
                }
                mensagensRecebidas.incrementAndGet();
                return;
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
