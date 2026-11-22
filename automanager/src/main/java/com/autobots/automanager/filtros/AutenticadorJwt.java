package com.autobots.automanager.filtros;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import com.autobots.automanager.jwt.ProvedorJwt;

/**
 * Transforma um token valido em autenticacao. O usuario e recarregado do banco a cada requisicao, entao perfis
 * alterados valem na hora, e credenciais excluidas ou inativadas deixam de autenticar mesmo com token nao expirado.
 */
class AutenticadorJwt {
    private final String jwt;
    private final ProvedorJwt provedorJwt;
    private final UserDetailsService servico;

    AutenticadorJwt(String jwt, ProvedorJwt provedorJwt, UserDetailsService servico) {
        this.jwt = jwt;
        this.provedorJwt = provedorJwt;
        this.servico = servico;
    }

    UsernamePasswordAuthenticationToken obterAutenticacao() {
        if (!provedorJwt.validarJwt(jwt)) return null;
        try {
            UserDetails usuario = servico.loadUserByUsername(provedorJwt.obterNomeUsuario(jwt));
            if (!usuario.isEnabled()) return null;
            return UsernamePasswordAuthenticationToken.authenticated(usuario, null, usuario.getAuthorities());
        } catch (UsernameNotFoundException e) {
            return null;
        }
    }
}
