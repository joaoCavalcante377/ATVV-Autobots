package com.autobots.automanager.filtros;

import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import com.autobots.automanager.jwt.ProvedorJwt;

/**
 * Filtro executado em toda requisicao: le o JWT do cabecalho Authorization e, se for valido, registra o usuario
 * autenticado no contexto de seguranca. Sem token valido a requisicao segue anonima e as rotas protegidas
 * respondem 401.
 */
public class Autorizador extends BasicAuthenticationFilter {
    private final ProvedorJwt provedorJwt;
    private final UserDetailsService servico;

    public Autorizador(AuthenticationManager gerenciadorAutenticacao, ProvedorJwt provedorJwt, UserDetailsService servico) {
        super(gerenciadorAutenticacao);
        this.provedorJwt = provedorJwt;
        this.servico = servico;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String cabecalho = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (new ValidadorCabecalho(cabecalho).validar()) {
            String jwt = new AnalisadorCabecalho(cabecalho).obterJwt();
            UsernamePasswordAuthenticationToken autenticacao = new AutenticadorJwt(jwt, provedorJwt, servico).obterAutenticacao();
            if (autenticacao != null) {
                autenticacao.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContext contexto = SecurityContextHolder.createEmptyContext();
                contexto.setAuthentication(autenticacao);
                SecurityContextHolder.setContext(contexto);
            }
        }
        chain.doFilter(request, response);
    }
}
