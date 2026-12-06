package com.autobots.microservicos.comum.teste;

import java.util.Date;
import java.util.List;
import com.autobots.microservicos.comum.seguranca.ChaveJwt;
import io.jsonwebtoken.Jwts;

/** Gera tokens no mesmo formato do automanager (sub, uid, perfis, HS512) para os testes. */
public final class TokensTeste {
    public static final String SEGREDO = "segredo-de-teste-com-mais-de-32-caracteres";

    private TokensTeste() {
    }

    public static String token(String nomeUsuario, long id, String... perfis) {
        return token(SEGREDO, 60_000, nomeUsuario, id, perfis);
    }

    public static String token(String segredo, long duracao, String nomeUsuario, long id, String... perfis) {
        Date agora = new Date();
        return "Bearer " + Jwts.builder().subject(nomeUsuario).issuedAt(agora).expiration(new Date(agora.getTime() + duracao))
                .claim("uid", id).claim("perfis", List.of(perfis)).signWith(ChaveJwt.de(segredo), Jwts.SIG.HS512).compact();
    }
}
