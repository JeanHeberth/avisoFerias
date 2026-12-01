package com.br.avisoferias.config;

import com.mongodb.MongoException;
import com.mongodb.client.MongoClient;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessResourceFailureException;

/**
 * {@link MongoClient} que não impede a aplicação de iniciar. Com uma URI mongodb+srv, o driver
 * consulta o DNS já ao criar o cliente, e sem internet essa criação falha. Aqui ela é tentada na
 * inicialização e, enquanto não der certo, de novo a cada uso do banco.
 */
@Slf4j
final class ClienteMongoSobDemanda implements InvocationHandler {

    private final Supplier<MongoClient> criacao;
    private MongoClient cliente;
    private boolean fechado;

    private ClienteMongoSobDemanda(Supplier<MongoClient> criacao) {
        this.criacao = criacao;
    }

    static MongoClient criar(Supplier<MongoClient> criacao) {
        ClienteMongoSobDemanda sobDemanda = new ClienteMongoSobDemanda(criacao);
        try {
            sobDemanda.obter();
        } catch (DataAccessResourceFailureException e) {
            // Só o tipo do erro: a mensagem do driver pode expor detalhes da conexão.
            log.warn("Banco de dados inacessível na inicialização: {}",
                    e.getCause().getClass().getSimpleName());
        }
        return (MongoClient) Proxy.newProxyInstance(MongoClient.class.getClassLoader(),
                new Class<?>[] {MongoClient.class}, sobDemanda);
    }

    @Override
    public Object invoke(Object proxy, Method metodo, Object[] argumentos) throws Throwable {
        switch (metodo.getName()) {
            case "equals":
                return proxy == argumentos[0];
            case "hashCode":
                return System.identityHashCode(proxy);
            case "toString":
                return "ClienteMongoSobDemanda";
            case "close":
                fechar();
                return null;
            default:
                try {
                    return metodo.invoke(obter(), argumentos);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                }
        }
    }

    private synchronized MongoClient obter() {
        if (fechado) {
            throw new IllegalStateException("O cliente do banco de dados já foi fechado.");
        }
        if (cliente == null) {
            try {
                cliente = criacao.get();
            } catch (MongoException e) {
                // Erros de URI malformada (IllegalArgumentException) continuam impedindo a inicialização.
                throw new DataAccessResourceFailureException("Não foi possível preparar a conexão com o banco.", e);
            }
        }
        return cliente;
    }

    private synchronized void fechar() {
        fechado = true;
        if (cliente != null) {
            cliente.close();
        }
    }
}
