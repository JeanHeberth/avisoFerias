package com.br.avisoferias.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.InetAddress;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Sem login, só aceita conexões do próprio computador: no Tomcat externo o server.address não
 * vale. Além disso, outro site aberto no navegador poderia chamar a aplicação local. Exige um Host
 * local (barra DNS rebinding) e, nas alterações, recusa um Origin diferente do próprio Host.
 * Navegadores enviam Origin em todo POST de outra origem; por isso, uma requisição sem Origin
 * é tratada como vinda de um cliente que não é navegador.
 * Por padrão só vale o computador local. Para acessar de outra máquina de uma rede privada
 * (por exemplo, Tailscale), liste os hosts em {@code aviso-ferias.acesso.hosts-permitidos} e as
 * redes de origem em {@code aviso-ferias.acesso.redes-permitidas} (CIDR).
 * Também proíbe exibir a página em frames, para outro site não induzir cliques nela.
 */
@Component
public class OrigemLocalFilter extends OncePerRequestFilter {

    private static final Pattern HOST_LOCAL =
            Pattern.compile("(127\\.0\\.0\\.1|localhost)(:\\d{1,5})?", Pattern.CASE_INSENSITIVE);
    private static final Set<String> METODOS_SEM_ALTERACAO = Set.of("GET", "HEAD", "OPTIONS");

    private final Set<String> hostsPermitidos;
    private final List<Rede> redesPermitidas;

    public OrigemLocalFilter(
            @Value("${aviso-ferias.acesso.hosts-permitidos:}") List<String> hostsPermitidos,
            @Value("${aviso-ferias.acesso.redes-permitidas:}") List<String> redesPermitidas) {
        this.hostsPermitidos = hostsPermitidos.stream().map(String::trim)
                .filter(h -> !h.isEmpty()).map(h -> h.toLowerCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        this.redesPermitidas = redesPermitidas.stream().map(String::trim)
                .filter(r -> !r.isEmpty()).map(Rede::de).toList();
    }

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

    private boolean permitida(HttpServletRequest request) throws IOException {
        // getRemoteAddr é sempre um IP literal: não há consulta de DNS.
        InetAddress remoto = InetAddress.getByName(request.getRemoteAddr());
        if (!remoto.isLoopbackAddress() && redesPermitidas.stream().noneMatch(r -> r.contem(remoto))) {
            return false;
        }
        String host = request.getHeader("Host");
        if (host == null || !hostPermitido(host)) {
            return false;
        }
        String origin = request.getHeader("Origin");
        return METODOS_SEM_ALTERACAO.contains(request.getMethod())
                || origin == null
                || origin.equalsIgnoreCase(request.getScheme() + "://" + host);
    }

    private boolean hostPermitido(String host) {
        if (HOST_LOCAL.matcher(host).matches()) {
            return true;
        }
        String semPorta = host.replaceFirst(":\\d{1,5}$", "").toLowerCase(Locale.ROOT);
        return hostsPermitidos.contains(semPorta);
    }

    /** Rede em notação CIDR, como 100.64.0.0/10. */
    private record Rede(byte[] base, int prefixo) {

        static Rede de(String cidr) {
            String[] partes = cidr.split("/", 2);
            try {
                byte[] base = InetAddress.getByName(partes[0]).getAddress();
                int prefixo = partes.length == 2 ? Integer.parseInt(partes[1]) : base.length * 8;
                if (prefixo < 0 || prefixo > base.length * 8) {
                    throw new IllegalArgumentException("Prefixo inválido em aviso-ferias.acesso.redes-permitidas");
                }
                return new Rede(base, prefixo);
            } catch (java.net.UnknownHostException | NumberFormatException e) {
                throw new IllegalArgumentException("Rede inválida em aviso-ferias.acesso.redes-permitidas");
            }
        }

        boolean contem(InetAddress endereco) {
            byte[] alvo = endereco.getAddress();
            if (alvo.length != base.length) {
                return false;
            }
            int bytesInteiros = prefixo / 8;
            for (int i = 0; i < bytesInteiros; i++) {
                if (alvo[i] != base[i]) {
                    return false;
                }
            }
            int bitsRestantes = prefixo % 8;
            if (bitsRestantes == 0) {
                return true;
            }
            int mascara = 0xFF << (8 - bitsRestantes) & 0xFF;
            return (alvo[bytesInteiros] & mascara) == (base[bytesInteiros] & mascara);
        }
    }
}
