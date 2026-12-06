package com.autobots.microservicos.comum.seguranca;

import java.io.IOException;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Set;
import javax.crypto.SecretKey;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;

/**
 * Le o cabecalho "Authorization: Bearer ..." de cada requisicao e, se o token tiver assinatura valida, assunto e nao
 * estiver expirado, registra o usuario com os perfis do token (ROLE_GERENTE, por exemplo). Sem token valido a
 * requisicao segue anonima e a configuracao de seguranca responde 401.
 */
public class FiltroJwt extends OncePerRequestFilter {
    private static final String PREFIXO = "Bearer ";

    private final SecretKey chave;

    public FiltroJwt(SecretKey chave) {
        this.chave = chave;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String cabecalho = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (cabecalho != null && cabecalho.startsWith(PREFIXO)) {
            UsuarioToken usuario = analisar(cabecalho.substring(PREFIXO.length()).strip());
            if (usuario != null) {
                var autoridades = usuario.perfis().stream().map(p -> new SimpleGrantedAuthority("ROLE_" + p)).toList();
                var autenticacao = UsernamePasswordAuthenticationToken.authenticated(usuario, null, autoridades);
                SecurityContext contexto = SecurityContextHolder.createEmptyContext();
                contexto.setAuthentication(autenticacao);
                SecurityContextHolder.setContext(contexto);
            }
        }
        chain.doFilter(request, response);
    }

    UsuarioToken analisar(String jwt) {
        Claims reivindicacoes;
        try {
            reivindicacoes = Jwts.parser().verifyWith(chave).build().parseSignedClaims(jwt).getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
        String nomeUsuario = reivindicacoes.getSubject();
        Date expiracao = reivindicacoes.getExpiration();
        if (nomeUsuario == null || nomeUsuario.isBlank() || expiracao == null) return null;
        Number id = reivindicacoes.get("uid", Number.class);
        Set<String> perfis = new LinkedHashSet<>();
        if (reivindicacoes.get("perfis") instanceof Collection<?> lista) lista.forEach(p -> perfis.add(String.valueOf(p)));
        return new UsuarioToken(nomeUsuario, id == null ? null : id.longValue(), Set.copyOf(perfis), jwt);
    }
}
