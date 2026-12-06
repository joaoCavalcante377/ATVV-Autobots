package com.autobots.microservicos.comum.modelos;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.autobots.microservicos.comum.http.ClienteServico;
import com.autobots.microservicos.comum.http.ClientesHttp;

/** Acesso ao automanager (automanager.url), onde estao os dados das lojas. */
@Component
public class Automanager {
    private final ClienteServico cliente;

    public Automanager(ClientesHttp clientes, @Value("${automanager.url:http://localhost:8080}") String url) {
        this.cliente = clientes.para("automanager", url);
    }

    public ClienteServico cliente() {
        return cliente;
    }

    /** Dados da empresa; 404 do automanager quando ela nao existe. */
    public EmpresaResumo empresa(long empresaId) {
        return cliente.obter(EmpresaResumo.class, "/empresas/{id}", empresaId);
    }
}
