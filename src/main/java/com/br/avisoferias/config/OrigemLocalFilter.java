package com.br.avisoferias.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.InetAddress;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Sem login, só aceita conexões do próprio computador: no Tomcat externo o server.address não
 * vale. Além disso, outro site aberto no navegador poderia chamar a aplicação local. Exige um Host
 * local (barra DNS rebinding) e, nas alterações, recusa um Origin diferente do próprio Host.
 * Navegadores enviam Origin em todo POST de outra origem; por isso, uma requisição sem Origin
 * é tratada como vinda de um cliente que não é navegador.
 * Também proíbe exibir a página em frames, para outro site não induzir cliques nela.
 */
@Component
public class OrigemLocalFilter extends OncePerRequestFilter {

    private static final Pattern HOST_LOCAL =
            Pattern.compile("(127\\.0\\.0\\.1|localhost)(:\\d{1,5})?", Pattern.CASE_INSENSITIVE);
    private static final Set<String> METODOS_SEM_ALTERACAO = Set.of("GET", "HEAD", "OPTIONS");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Content-Security-Policy", "frame-ancestors 'none'");
        if (!permitida(request)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("text/plain;charset=UTF-8");
            response.getWriter().write("Requisição recusada: use a aplicação pela página local.");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static boolean permitida(HttpServletRequest request) throws IOException {
        // getRemoteAddr é sempre um IP literal: não há consulta de DNS.
        if (!InetAddress.getByName(request.getRemoteAddr()).isLoopbackAddress()) {
            return false;
        }
        String host = request.getHeader("Host");
        if (host == null || !HOST_LOCAL.matcher(host).matches()) {
            return false;
        }
        String origin = request.getHeader("Origin");
        return METODOS_SEM_ALTERACAO.contains(request.getMethod())
                || origin == null
                || origin.equalsIgnoreCase(request.getScheme() + "://" + host);
    }
}
