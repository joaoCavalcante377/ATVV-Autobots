package com.autobots.automanager.jwt;

import java.util.Collection;
import java.util.Date;
import java.util.List;
import javax.crypto.SecretKey;
import io.jsonwebtoken.Jwts;

/**
 * Gera o token assinado (HS512) com o nome de usuario como assunto. Desde a ATVV o token tambem leva o ID do usuario
 * (uid) e os perfis (perfis), para que os micro-servicos autorizem a requisicao sem consultar o banco.
 */
class GeradorJwt {
    private final SecretKey chave;
    private final Date emissao;
    private final Date expiracao;

    GeradorJwt(SecretKey chave, long duracao) {
        this.chave = chave;
        this.emissao = new Date();
        this.expiracao = new Date(emissao.getTime() + duracao);
    }

    String gerarJwt(String nomeUsuario, Long usuarioId, Collection<String> perfis) {
        var construtor = Jwts.builder().subject(nomeUsuario).issuedAt(emissao).expiration(expiracao);
        if (usuarioId != null) construtor.claim("uid", usuarioId);
        construtor.claim("perfis", perfis == null ? List.of() : perfis.stream().sorted().toList());
        return construtor.signWith(chave, Jwts.SIG.HS512).compact();
    }

    Date getExpiracao() {
        return expiracao;
    }
}
