package com.br.avisoferias;

import static org.assertj.core.api.Assertions.assertThat;

import com.mongodb.client.MongoClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(MongoTemporarioConfig.class)
class AvisoFeriasApplicationTests {

    @Autowired
    private MongoClient mongoClient;

    @Test
    void contextLoads() {
    }

    @Test
    void clienteDeTesteConectaSomenteEmHostLocal() {
        var cluster = mongoClient.getClusterDescription().getClusterSettings();
        // com mongodb+srv, getHosts() traz o padrão 127.0.0.1; o destino real fica em srvHost
        assertThat(cluster.getSrvHost()).isNull();
        assertThat(cluster.getHosts())
                .allSatisfy(host -> assertThat(host.getHost()).isIn("localhost", "127.0.0.1"));
    }

}
