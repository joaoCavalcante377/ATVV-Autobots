package com.autobots.automanager.adaptadores;

import java.util.Locale;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.autobots.automanager.entidades.CredencialUsuarioSenha;
import com.autobots.automanager.entidades.Usuario;
import com.autobots.automanager.repositorios.CredencialRepositorio;
import com.autobots.automanager.repositorios.UsuarioRepositorio;

/** Carrega o usuario pela credencial USUARIO_SENHA, tanto no login quanto a cada requisicao com token. */
@Service
public class UserDetailsServiceImpl implements UserDetailsService {
    private final CredencialRepositorio credenciais;
    private final UsuarioRepositorio usuarios;

    public UserDetailsServiceImpl(CredencialRepositorio credenciais, UsuarioRepositorio usuarios) {
        this.credenciais = credenciais;
        this.usuarios = usuarios;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String nomeUsuario) throws UsernameNotFoundException {
        String nome = nomeUsuario == null ? "" : nomeUsuario.strip().toLowerCase(Locale.ROOT);
        CredencialUsuarioSenha credencial = credenciais.porNomeUsuario(nome)
                .orElseThrow(() -> new UsernameNotFoundException("Credencial nao encontrada"));
        Usuario usuario = usuarios.donoDaCredencial(credencial.getId())
                .orElseThrow(() -> new UsernameNotFoundException("Credencial sem usuario"));
        return new UserDetailsImpl(usuario, credencial);
    }
}
