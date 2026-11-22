package com.autobots.automanager.configuracao;

import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import com.autobots.automanager.enumeracoes.PerfilUsuario;
import com.autobots.automanager.enumeracoes.TipoCredencial;
import com.autobots.automanager.repositorios.UsuarioRepositorio;
import com.autobots.automanager.requisicoes.CredencialRequisicao;
import com.autobots.automanager.requisicoes.UsuarioRequisicao;
import com.autobots.automanager.servicos.CredencialServico;
import com.autobots.automanager.servicos.UsuarioServico;

/**
 * Garante que exista um administrador para o primeiro acesso. Como todas as rotas exigem login e so o administrador
 * cadastra outros administradores, sem ele ninguem conseguiria usar a API. Usuario e senha vem de
 * automanager.administrador.usuario e automanager.administrador.senha (variavel AUTOMANAGER_ADMIN_SENHA).
 */
@Component
@Order(0)
public class AdministradorInicial implements CommandLineRunner {
    private static final Logger LOG = LoggerFactory.getLogger(AdministradorInicial.class);
    private final UsuarioRepositorio repositorio;
    private final UsuarioServico usuarios;
    private final CredencialServico credenciais;
    private final String nomeUsuario;
    private final String senha;

    public AdministradorInicial(UsuarioRepositorio repositorio, UsuarioServico usuarios, CredencialServico credenciais,
            @Value("${automanager.administrador.usuario:admin}") String nomeUsuario,
            @Value("${automanager.administrador.senha}") String senha) {
        this.repositorio = repositorio;
        this.usuarios = usuarios;
        this.credenciais = credenciais;
        this.nomeUsuario = nomeUsuario;
        this.senha = senha;
    }

    @Override
    public void run(String... args) {
        if (repositorio.contarComPerfil(PerfilUsuario.ADMINISTRADOR) > 0) return;
        var administrador = usuarios.criar(new UsuarioRequisicao("Administrador", null, Set.of(PerfilUsuario.ADMINISTRADOR),
                null, List.of(), List.of(), List.of()), null);
        credenciais.criar(administrador.getId(), new CredencialRequisicao(TipoCredencial.USUARIO_SENHA, nomeUsuario, senha, null, false));
        LOG.warn("Administrador inicial criado com o usuario '{}'. Troque a senha padrao em PUT /credenciais/<id>", nomeUsuario);
    }
}
