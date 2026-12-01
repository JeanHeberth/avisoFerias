package com.br.avisoferias.aviso;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;

/** Confere o application.yaml principal: os testes de envio desligam o TLS para usar um servidor local. */
class ConfiguracaoDoGmailTests {

    @Test
    void usaOSmtpDoGmailComTlsObrigatorioTemposLimiteEVariaveisDeAmbiente() throws IOException {
        MutablePropertySources fontes = new MutablePropertySources();
        new YamlPropertySourceLoader().load("principal", new ClassPathResource("application.yaml"))
                .forEach(fontes::addLast);
        var yaml = new PropertySourcesPropertyResolver(fontes);
        String smtp = "spring.mail.properties.mail.smtp.";

        assertThat(yaml.getProperty("spring.mail.host")).isEqualTo("smtp.gmail.com");
        assertThat(yaml.getProperty("spring.mail.port")).isEqualTo("587");
        for (String ligado : new String[] {"auth", "starttls.enable", "starttls.required", "ssl.checkserveridentity"}) {
            assertThat(yaml.getProperty(smtp + ligado)).as(ligado).isEqualTo("true");
        }
        for (String limite : new String[] {"connectiontimeout", "timeout", "writetimeout"}) {
            assertThat(yaml.getProperty(smtp + limite, Integer.class)).as(limite).isPositive();
        }
        // sem as variáveis, os valores ficam vazios e a aplicação inicia
        assertThat(yaml.getProperty("spring.mail.username")).isEmpty();
        assertThat(yaml.getProperty("spring.mail.password")).isEmpty();
        assertThat(yaml.getProperty("aviso-ferias.email.destino")).isEmpty();
    }
}
