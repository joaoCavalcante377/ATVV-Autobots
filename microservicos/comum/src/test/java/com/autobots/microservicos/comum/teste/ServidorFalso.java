package com.autobots.microservicos.comum.teste;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Servidor HTTP minimo que faz o papel do automanager ou de outro micro-servico nos testes. Cada rota (caminho com a
 * query, por exemplo "/usuarios?empresaId=1&perfil=CLIENTE") devolve uma resposta fixa; rotas sem resposta devolvem 404.
 * Guarda as requisicoes recebidas para conferir o repasse do token.
 */
public class ServidorFalso implements AutoCloseable {
    public record Requisicao(String rota, String autorizacao) {
    }

    private record Resposta(int status, String corpo) {
    }

    private final HttpServer servidor;
    private final Map<String, Resposta> respostas = new ConcurrentHashMap<>();
    private final List<Requisicao> recebidas = new CopyOnWriteArrayList<>();

    public ServidorFalso() {
        try {
            servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        servidor.createContext("/", this::responder);
        servidor.start();
    }

    public String url() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    public ServidorFalso responder(String rota, String corpoJson) {
        return responder(rota, 200, corpoJson);
    }

    public ServidorFalso responder(String rota, int status, String corpoJson) {
        respostas.put(rota, new Resposta(status, corpoJson));
        return this;
    }

    public List<Requisicao> recebidas() {
        return recebidas;
    }

    public void limpar() {
        respostas.clear();
        recebidas.clear();
    }

    private void responder(HttpExchange troca) throws IOException {
        String rota = troca.getRequestURI().getRawPath()
                + (troca.getRequestURI().getRawQuery() == null ? "" : "?" + troca.getRequestURI().getRawQuery());
        recebidas.add(new Requisicao(rota, troca.getRequestHeaders().getFirst("Authorization")));
        Resposta resposta = respostas.getOrDefault(rota,
                new Resposta(404, "{\"status\":404,\"title\":\"Not Found\",\"detail\":\"Rota sem resposta: " + rota + "\"}"));
        byte[] corpo = resposta.corpo().getBytes(StandardCharsets.UTF_8);
        troca.getResponseHeaders().add("Content-Type", resposta.status() < 400 ? "application/hal+json" : "application/problem+json");
        troca.sendResponseHeaders(resposta.status(), corpo.length);
        try (OutputStream saida = troca.getResponseBody()) {
            saida.write(corpo);
        }
    }

    @Override
    public void close() {
        servidor.stop(0);
    }
}
