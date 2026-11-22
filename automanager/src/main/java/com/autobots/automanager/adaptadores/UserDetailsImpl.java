package com.autobots.automanager.adaptadores;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import com.autobots.automanager.entidades.CredencialUsuarioSenha;
import com.autobots.automanager.entidades.Usuario;
import com.autobots.automanager.enumeracoes.PerfilUsuario;

/**
 * Usuario autenticado, na forma que o Spring Security entende. Guarda apenas os dados necessarios para autorizar
 * a requisicao: id, perfis e a credencial usada. Cada perfil vira uma autoridade ROLE_<PERFIL>.
 */
@SuppressWarnings("serial")
public class UserDetailsImpl implements UserDetails {
    private final long usuarioId;
    private final String nome;
    private final Set<PerfilUsuario> perfis;
    private final String nomeUsuario;
    private final String senha;
    private final boolean ativo;

    public UserDetailsImpl(Usuario usuario, CredencialUsuarioSenha credencial) {
        this.usuarioId = usuario.getId();
        this.nome = usuario.getNome();
        this.perfis = usuario.getPerfis().isEmpty() ? EnumSet.noneOf(PerfilUsuario.class) : EnumSet.copyOf(usuario.getPerfis());
        this.nomeUsuario = credencial.getNomeUsuario();
        this.senha = credencial.getSenha();
        this.ativo = !credencial.isInativo();
    }

    public long getUsuarioId() {
        return usuarioId;
    }

    public String getNome() {
        return nome;
    }

    public Set<PerfilUsuario> getPerfis() {
        return perfis;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return perfis.stream().map(p -> new SimpleGrantedAuthority(p.autoridade())).toList();
    }

    @Override
    public String getPassword() {
        return senha;
    }

    @Override
    public String getUsername() {
        return nomeUsuario;
    }

    /** Credenciais marcadas como inativas nao autenticam, nem por senha nem por token. */
    @Override
    public boolean isEnabled() {
        return ativo;
    }
}
