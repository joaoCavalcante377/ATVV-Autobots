package com.autobots.microservicos.comum.http;

import org.springframework.http.HttpStatusCode;

/** Falha ao consultar outro servico: resposta de erro (status) ou servico fora do ar (status nulo). */
public class ErroServicoRemoto extends RuntimeException {
    private final String servico;
    private final HttpStatusCode status;

    public ErroServicoRemoto(String servico, HttpStatusCode status, String detalhe, Throwable causa) {
        super(detalhe, causa);
        this.servico = servico;
        this.status = status;
    }

    public String getServico() {
        return servico;
    }

    /** Status devolvido pelo servico remoto; nulo quando ele nao respondeu. */
    public HttpStatusCode getStatus() {
        return status;
    }
}
