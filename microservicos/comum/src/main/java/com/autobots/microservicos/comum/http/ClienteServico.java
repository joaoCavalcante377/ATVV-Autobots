package com.autobots.microservicos.comum.http;

import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import com.autobots.microservicos.comum.seguranca.UsuarioToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Cliente HTTP de outro servico (o automanager ou outro micro-servico). Repassa o JWT de quem fez a requisicao, de
 * modo que o servico chamado tambem autentica e autoriza o mesmo usuario, e converte falhas em {@link ErroServicoRemoto}.
 */
public class ClienteServico {
    private static final MediaType HAL = MediaType.parseMediaType("application/hal+json");

    private final String nome;
    private final RestClient rest;
    private final ObjectMapper json;

    public ClienteServico(String nome, RestClient rest, ObjectMapper json) {
        this.nome = nome;
        this.rest = rest;
        this.json = json;
    }

    public String getNome() {
        return nome;
    }

    /** GET que devolve o corpo convertido para o tipo informado. */
    public <T> T obter(Class<T> tipo, String caminho, Object... variaveis) {
        try {
            return rest.get().uri(caminho, variaveis).accept(HAL, MediaType.APPLICATION_JSON)
                    .headers(this::repassarToken).retrieve().body(tipo);
        } catch (RestClientResponseException e) {
            throw new ErroServicoRemoto(nome, e.getStatusCode(), detalhe(e), e);
        } catch (ResourceAccessException e) {
            throw new ErroServicoRemoto(nome, null, "O servico " + nome + " nao respondeu", e);
        }
    }

    /**
     * GET de uma colecao HAL do automanager: devolve os itens de _embedded.{relacao}. Uma colecao vazia nao tem
     * _embedded e resulta em lista vazia.
     */
    public <T> List<T> listar(Class<T> tipo, String relacao, String caminho, Object... variaveis) {
        JsonNode itens = obter(JsonNode.class, caminho, variaveis).path("_embedded").path(relacao);
        List<T> resultado = new ArrayList<>();
        for (JsonNode item : itens) resultado.add(json.convertValue(item, tipo));
        return resultado;
    }

    private void repassarToken(HttpHeaders cabecalhos) {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacao != null && autenticacao.getPrincipal() instanceof UsuarioToken usuario) {
            cabecalhos.setBearerAuth(usuario.jwt());
        }
    }

    /** Usa o campo detail do problem+json do servico remoto, quando houver. */
    private String detalhe(RestClientResponseException e) {
        try {
            String detalhe = json.readTree(e.getResponseBodyAsString()).path("detail").asText("");
            if (!detalhe.isBlank()) return detalhe;
        } catch (Exception ignorada) {
            // corpo vazio ou que nao e JSON
        }
        return "O servico " + nome + " respondeu " + e.getStatusCode().value();
    }
}
