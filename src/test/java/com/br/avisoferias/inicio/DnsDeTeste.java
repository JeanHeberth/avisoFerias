package com.br.avisoferias.inicio;

import com.mongodb.internal.dns.JndiDnsClient;
import com.mongodb.spi.dns.DnsClient;
import com.mongodb.spi.dns.DnsClientProvider;
import com.mongodb.spi.dns.DnsException;
import java.util.List;

/**
 * DNS dos testes, registrado em META-INF/services. Para o domínio fictício abaixo, simula o
 * computador sem rede (a consulta falha) e a volta dela. Os demais nomes vão ao DNS real.
 */
public class DnsDeTeste implements DnsClientProvider {

    static final String DOMINIO = "sem-rede.invalid";

    static volatile boolean semRede = true;
    static volatile int portaDoBanco;

    @Override
    public DnsClient create() {
        DnsClient real = new JndiDnsClient();
        return (nome, tipo) -> {
            if (!nome.endsWith(DOMINIO)) {
                return real.getResourceRecordData(nome, tipo);
            }
            if (semRede) {
                throw new DnsException("Sem rede (simulado)", null);
            }
            return "SRV".equals(tipo)
                    ? List.of("0 0 " + portaDoBanco + " banco." + DOMINIO + ".")
                    : List.of();
        };
    }
}
