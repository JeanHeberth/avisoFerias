package com.br.avisoferias.config;

import static java.util.concurrent.TimeUnit.MILLISECONDS;

import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.mongodb.autoconfigure.MongoClientFactory;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;

@Configuration(proxyBeanMethods = false)
public class MongoConfig {

    /** Grava LocalDate como meia-noite UTC, para a data não mudar com o fuso do computador. */
    @Bean
    MongoCustomConversions mongoCustomConversions() {
        return MongoCustomConversions.create(adapter -> adapter.useNativeDriverJavaTimeCodecs());
    }

    /** Substitui o cliente do Spring Boot, mantendo a mesma configuração, para o banco não ser exigido ao iniciar. */
    @Bean
    MongoClient mongo(ObjectProvider<MongoClientSettingsBuilderCustomizer> customizers,
            MongoClientSettings settings) {
        List<MongoClientSettingsBuilderCustomizer> emOrdem = customizers.orderedStream().toList();
        return ClienteMongoSobDemanda.criar(() -> new MongoClientFactory(emOrdem).createMongoClient(settings));
    }

    /** Limita a espera pelo banco, para a página mostrar o erro em vez de ficar carregando. */
    @Bean
    MongoClientSettingsBuilderCustomizer limiteDeEsperaDoBanco(
            @Value("${aviso-ferias.mongodb.limite-de-espera}") Duration limite) {
        int milissegundos = Math.toIntExact(limite.toMillis());
        return builder -> builder
                .applyToClusterSettings(cluster -> cluster.serverSelectionTimeout(milissegundos, MILLISECONDS))
                .applyToSocketSettings(socket -> socket
                        .connectTimeout(milissegundos, MILLISECONDS)
                        .readTimeout(milissegundos, MILLISECONDS));
    }
}
