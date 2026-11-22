package com.autobots.automanager.filtros;

import java.io.IOException;
import java.util.LinkedHashMap;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Respostas 401 e 403 dos filtros de seguranca, no mesmo formato application/problem+json do restante da API. */
public class RespostasSeguranca {
    private final ObjectMapper json;

    public RespostasSeguranca(ObjectMapper json) {
        this.json = json;
    }

    public void escrever(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String detalhe)
            throws IOException {
        var problema = new LinkedHashMap<String, Object>();
        problema.put("type", "about:blank");
        problema.put("title", status.getReasonPhrase());
        problema.put("status", status.value());
        problema.put("detail", detalhe);
        problema.put("instance", request.getRequestURI());
        response.setStatus(status.value());
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        if (status == HttpStatus.UNAUTHORIZED) response.setHeader("WWW-Authenticate", "Bearer");
        json.writeValue(response.getOutputStream(), problema);
    }

    /** Requisicao sem token, com token invalido, expirado ou de credencial inativa. */
    public AuthenticationEntryPoint naoAutenticado() {
        return (request, response, ex) -> escrever(request, response, HttpStatus.UNAUTHORIZED,
                "Autenticacao necessaria: faca login em POST /login e envie o cabecalho Authorization: Bearer <token>");
    }

    /** Usuario autenticado sem permissao para a operacao. */
    public AccessDeniedHandler acessoNegado() {
        return (request, response, ex) -> escrever(request, response, HttpStatus.FORBIDDEN,
                "O perfil do usuario nao permite esta operacao");
    }
}
