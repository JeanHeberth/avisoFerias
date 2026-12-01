package com.br.avisoferias;

import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class AvisoFeriasApplication {

    public static void main(String[] args) {
        var aplicacao = new SpringApplication(AvisoFeriasApplication.class);
        // Lê o .env da pasta de execução, se existir; variáveis do ambiente têm precedência.
        // Fica aqui, e não no application.yaml, para os testes nunca lerem as credenciais reais.
        aplicacao.setDefaultProperties(Map.of("spring.config.import", "optional:file:.env[.properties]"));
        aplicacao.run(args);
    }

}
