package com.autobots.automanager.filtros;

import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import com.autobots.automanager.adaptadores.UserDetailsImpl;
import com.autobots.automanager.jwt.ProvedorJwt;
import com.autobots.automanager.representacoes.LoginResposta;
import com.autobots.automanager.requisicoes.LoginRequisicao;
import com.autobots.automanager.servicos.CredencialServico;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Filtro do login (POST /login). Recebe nomeUsuario e senha em JSON, confere a senha com o hash BCrypt e,
 * se estiver correta, devolve o JWT no cabecalho Authorization e no corpo da resposta.
 */
public class Autenticador extends UsernamePasswordAuthenticationFilter {
    private final ProvedorJwt provedorJwt;
    private final CredencialServico credenciais;
    private final ObjectMapper json;
    private final RespostasSeguranca respostas;

    public Autenticador(AuthenticationManager gerenciadorAutenticacao, ProvedorJwt provedorJwt, CredencialServico credenciais,
            ObjectMapper json) {
        super(gerenciadorAutenticacao);
        this.provedorJwt = provedorJwt;
        this.credenciais = credenciais;
        this.json = json;
        this.respostas = new RespostasSeguranca(json);
    }

    @Override
    public Authentication attemptAuthentication(HttpServletRequest request, HttpServletResponse response)
            throws AuthenticationException {
        LoginRequisicao login;
        try {
            login = json.readValue(request.getInputStream(), LoginRequisicao.class);
        } catch (IOException e) {
            login = null;
        }
        String nomeUsuario = login == null || login.nomeUsuario() == null ? "" : login.nomeUsuario();
        String senha = login == null || login.senha() == null ? "" : login.senha();
        return getAuthenticationManager().authenticate(UsernamePasswordAuthenticationToken.unauthenticated(nomeUsuario, senha));
    }

    @Override
    protected void successfulAuthentication(HttpServletRequest request, HttpServletResponse response, FilterChain chain,
            Authentication autenticacao) throws IOException {
        UserDetailsImpl usuario = (UserDetailsImpl) autenticacao.getPrincipal();
        ProvedorJwt.Token token = provedorJwt.proverJwt(usuario.getUsername(), usuario.getUsuarioId(),
                usuario.getPerfis().stream().map(Enum::name).toList());
        credenciais.registrarAcesso(usuario.getUsername());
        response.setStatus(HttpStatus.OK.value());
        response.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token.jwt());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        json.writeValue(response.getOutputStream(), new LoginResposta("Bearer", token.jwt(), token.expiracao(),
                usuario.getUsuarioId(), usuario.getNome(), usuario.getPerfis()));
    }

    @Override
    protected void unsuccessfulAuthentication(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException falha) throws IOException {
        respostas.escrever(request, response, HttpStatus.UNAUTHORIZED, "Nome de usuario ou senha invalidos, ou credencial inativa");
    }
}
