package com.br.avisoferias;

import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;

@SpringBootApplication
public class AvisoFeriasApplication extends SpringBootServletInitializer {

    // Usado só no Tomcat externo, onde o main não roda: a configuração vem do ambiente do Tomcat.
    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder aplicacao) {
        return aplicacao.sources(AvisoFeriasApplication.class);
    }

    public static void main(String[] args) {
        var aplicacao = new SpringApplication(AvisoFeriasApplication.class);
        // Lê o .env da pasta de execução, se existir; variáveis do ambiente têm precedência.
        // Fica aqui, e não no application.yaml, para os testes nunca lerem as credenciais reais.
        aplicacao.setDefaultProperties(Map.of("spring.config.import", "optional:file:.env[.properties]"));
        aplicacao.run(args);
    }

}
