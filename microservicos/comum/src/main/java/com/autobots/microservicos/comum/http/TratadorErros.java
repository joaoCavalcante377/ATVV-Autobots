package com.autobots.microservicos.comum.http;

import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Erros em application/problem+json. Os status 400, 401, 403, 404 e 503 devolvidos pelo servico chamado sao repassados
 * (503 indica que um servico mais adiante na cadeia esta fora do ar); outros erros dele viram 502, e um servico que
 * nao responde vira 503.
 */
@RestControllerAdvice
public class TratadorErros extends ResponseEntityExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(TratadorErros.class);

    @ExceptionHandler(ErroServicoRemoto.class)
    public ProblemDetail servicoRemoto(ErroServicoRemoto erro, WebRequest requisicao) {
        HttpStatusCode remoto = erro.getStatus();
        HttpStatusCode status;
        if (remoto == null) {
            status = HttpStatus.SERVICE_UNAVAILABLE;
        } else if (remoto.value() == 400 || remoto.value() == 401 || remoto.value() == 403 || remoto.value() == 404
                || remoto.value() == 503) {
            status = remoto;
        } else {
            status = HttpStatus.BAD_GATEWAY;
        }
        if (status.is5xxServerError()) LOG.warn("Falha ao consultar {}: {}", erro.getServico(), erro.getMessage());
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, erro.getMessage());
        problema.setProperty("servico", erro.getServico());
        return comInstancia(problema, requisicao);
    }

    private static ProblemDetail comInstancia(ProblemDetail problema, WebRequest requisicao) {
        if (requisicao instanceof ServletWebRequest web) problema.setInstance(URI.create(web.getRequest().getRequestURI()));
        return problema;
    }
}
