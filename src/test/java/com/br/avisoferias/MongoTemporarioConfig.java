package com.br.avisoferias;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

/** MongoDB descartável usado pelos testes no lugar do banco configurado no ambiente. */
@TestConfiguration(proxyBeanMethods = false)
public class MongoTemporarioConfig {

    public static final DockerImageName IMAGEM = DockerImageName.parse("mongo:7.0");

    @Bean
    @ServiceConnection
    MongoDBContainer mongoTemporario() {
        return new MongoDBContainer(IMAGEM);
    }
}
