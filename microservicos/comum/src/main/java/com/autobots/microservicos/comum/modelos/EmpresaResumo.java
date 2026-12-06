package com.autobots.microservicos.comum.modelos;

import java.time.OffsetDateTime;

/** Identificacao da empresa (loja) consultada, presente em todas as respostas. */
public record EmpresaResumo(Long id, String razaoSocial, String nomeFantasia, OffsetDateTime cadastro) {
}
