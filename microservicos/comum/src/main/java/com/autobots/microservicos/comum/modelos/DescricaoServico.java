package com.autobots.microservicos.comum.modelos;

import java.util.List;

/** Resposta publica de GET /: o que o micro-servico entrega e como usa-lo. */
public record DescricaoServico(String servico, String descricao, List<String> rotas, String autenticacao) {
    public static DescricaoServico de(String servico, String descricao, String... rotas) {
        return new DescricaoServico(servico, descricao, List.of(rotas),
                "Faca login em POST /login no automanager e envie o token no cabecalho Authorization: Bearer <token>. "
                        + "Perfis permitidos: ADMINISTRADOR e GERENTE.");
    }
}
