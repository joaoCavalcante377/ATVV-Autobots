package com.autobots.automanager.jwt;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import io.jsonwebtoken.security.Keys;

/**
 * Ponto unico para gerar e validar os JWT da aplicacao.
 * O segredo vem de automanager.jwt.segredo (variavel AUTOMANAGER_JWT_SEGREDO) e e convertido em uma chave de 512 bits
 * com SHA-512. Sem segredo configurado, uma chave aleatoria e gerada a cada inicializacao.
 */
@Component
public class ProvedorJwt {
    private static final Logger LOG = LoggerFactory.getLogger(ProvedorJwt.class);
    private static final int TAMANHO_MINIMO_SEGREDO = 32;

    private final SecretKey chave;
    private final long duracao;

    public ProvedorJwt(@Value("${automanager.jwt.segredo:}") String segredo, @Value("${automanager.jwt.duracao:3600000}") long duracao) {
        if (duracao <= 0) throw new IllegalStateException("automanager.jwt.duracao precisa ser positiva");
        this.chave = Keys.hmacShaKeyFor(bytesDaChave(segredo));
        this.duracao = duracao;
    }

    private static byte[] bytesDaChave(String segredo) {
        if (segredo == null || segredo.isBlank()) {
            LOG.warn("automanager.jwt.segredo nao configurado: usando chave aleatoria; os tokens deixam de valer ao reiniciar");
            byte[] aleatorio = new byte[64];
            new SecureRandom().nextBytes(aleatorio);
            return aleatorio;
        }
        if (segredo.length() < TAMANHO_MINIMO_SEGREDO) {
            throw new IllegalStateException("automanager.jwt.segredo precisa ter pelo menos " + TAMANHO_MINIMO_SEGREDO + " caracteres");
        }
        try {
            return MessageDigest.getInstance("SHA-512").digest(segredo.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Token emitido no login. */
    public record Token(String jwt, Date expiracao) {
    }

    public Token proverJwt(String nomeUsuario, Long usuarioId, Collection<String> perfis) {
        GeradorJwt gerador = new GeradorJwt(chave, duracao);
        return new Token(gerador.gerarJwt(nomeUsuario, usuarioId, perfis), gerador.getExpiracao());
    }

    /** Token sem ID nem perfis, usado nos testes. */
    public Token proverJwt(String nomeUsuario) {
        return proverJwt(nomeUsuario, null, List.of());
    }

    public boolean validarJwt(String jwt) {
        return new ValidadorJwt().validar(new AnalisadorJwt(chave, jwt).obterReivindicacoes());
    }

    public String obterNomeUsuario(String jwt) {
        AnalisadorJwt analisador = new AnalisadorJwt(chave, jwt);
        return analisador.obterNomeUsuario(analisador.obterReivindicacoes());
    }
}
