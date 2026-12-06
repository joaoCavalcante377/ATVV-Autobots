package com.autobots.microservicos.comum.seguranca;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import javax.crypto.SecretKey;
import io.jsonwebtoken.security.Keys;

/**
 * Converte o segredo compartilhado com o automanager na chave HS512 que confere a assinatura dos tokens.
 * A conversao (SHA-512 do texto) e a mesma do ProvedorJwt do automanager.
 */
public final class ChaveJwt {
    public static final int TAMANHO_MINIMO_SEGREDO = 32;

    private ChaveJwt() {
    }

    public static SecretKey de(String segredo) {
        if (segredo == null || segredo.isBlank()) {
            throw new IllegalStateException("Configure a variavel AUTOMANAGER_JWT_SEGREDO com o mesmo segredo usado pelo automanager");
        }
        if (segredo.length() < TAMANHO_MINIMO_SEGREDO) {
            throw new IllegalStateException("AUTOMANAGER_JWT_SEGREDO precisa ter pelo menos " + TAMANHO_MINIMO_SEGREDO + " caracteres");
        }
        try {
            return Keys.hmacShaKeyFor(MessageDigest.getInstance("SHA-512").digest(segredo.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
