package com.autobots.automanager.enumeracoes;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Perfis de usuario. ADMINISTRADOR, GERENTE, VENDEDOR e CLIENTE seguem a tabela de autorizacoes dos investidores.
 * FORNECEDOR e um perfil de cadastro: identifica quem fornece mercadorias e nao concede permissoes na API.
 */
public enum PerfilUsuario {
    ADMINISTRADOR, GERENTE, VENDEDOR, CLIENTE, FORNECEDOR;

    /** Perfis que podem aparecer como funcionario responsavel por uma venda. */
    public static final Set<PerfilUsuario> VENDEM = Collections.unmodifiableSet(EnumSet.of(GERENTE, VENDEDOR));

    /** Nome da autoridade usada pelo Spring Security, por exemplo ROLE_GERENTE. */
    public String autoridade() {
        return "ROLE_" + name();
    }
}
