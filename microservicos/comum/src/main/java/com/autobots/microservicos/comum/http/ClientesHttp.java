package com.autobots.microservicos.comum.http;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Cria os clientes HTTP dos servicos chamados, com tempo limite de conexao e de resposta. */
@Component
public class ClientesHttp {
    private final RestClient.Builder construtor;
    private final ObjectMapper json;
    private final Duration conexao;
    private final Duration leitura;

    public ClientesHttp(RestClient.Builder construtor, ObjectMapper json,
            @Value("${microservico.http.tempo-conexao:3s}") Duration conexao,
            @Value("${microservico.http.tempo-resposta:15s}") Duration leitura) {
        this.construtor = construtor;
        this.json = json;
        this.conexao = conexao;
        this.leitura = leitura;
    }

    public ClienteServico para(String nome, String urlBase) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(conexao);
        fabrica.setReadTimeout(leitura);
        return new ClienteServico(nome, construtor.clone().baseUrl(urlBase).requestFactory(fabrica).build(), json);
    }
}
