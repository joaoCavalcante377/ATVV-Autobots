package com.autobots.automanager.jwt;

import javax.crypto.SecretKey;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;

/** Confere a assinatura do token e extrai as reivindicacoes (claims). Token adulterado ou expirado resulta em null. */
class AnalisadorJwt {
    private final SecretKey chave;
    private final String jwt;

    AnalisadorJwt(SecretKey chave, String jwt) {
        this.chave = chave;
        this.jwt = jwt;
    }

    Claims obterReivindicacoes() {
        try {
            return Jwts.parser().verifyWith(chave).build().parseSignedClaims(jwt).getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    String obterNomeUsuario(Claims reivindicacoes) {
        return reivindicacoes == null ? null : reivindicacoes.getSubject();
    }
}
