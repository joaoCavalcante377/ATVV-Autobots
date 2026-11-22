package com.autobots.automanager.jwt;

import java.util.Date;
import javax.crypto.SecretKey;
import io.jsonwebtoken.Jwts;

/** Gera o token assinado (HS512) com o nome de usuario como assunto. */
class GeradorJwt {
    private final SecretKey chave;
    private final Date emissao;
    private final Date expiracao;

    GeradorJwt(SecretKey chave, long duracao) {
        this.chave = chave;
        this.emissao = new Date();
        this.expiracao = new Date(emissao.getTime() + duracao);
    }

    String gerarJwt(String nomeUsuario) {
        return Jwts.builder().subject(nomeUsuario).issuedAt(emissao).expiration(expiracao)
                .signWith(chave, Jwts.SIG.HS512).compact();
    }

    Date getExpiracao() {
        return expiracao;
    }
}
