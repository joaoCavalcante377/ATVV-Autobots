package com.autobots.automanager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import com.autobots.automanager.jwt.ProvedorJwt;
import com.jayway.jsonpath.JsonPath;

/**
 * Autenticacao por JWT e autorizacao por perfil (Tabela 1 do enunciado).
 * Cada teste comeca com uma empresa e um usuario de cada perfil, todos com senha "123456".
 */
@SpringBootTest(properties = "automanager.jwt.segredo=" + SegurancaTests.SEGREDO)
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class SegurancaTests {
    static final String SEGREDO = "segredo-de-teste-com-mais-de-32-caracteres";
    private static final MediaType HAL = MediaType.parseMediaType("application/hal+json");

    @Autowired
    private MockMvc mvc;

    private String admin;
    private long empresa;
    private long gerente;
    private long vendedor;
    private long outroVendedor;
    private long cliente;
    private long outroCliente;
    private long fornecedor;
    private long mercadoria;
    private long servico;

    /** Faz login e devolve o valor do cabecalho Authorization para as proximas requisicoes. */
    static String login(MockMvc mvc, String nomeUsuario, String senha) throws Exception {
        String corpo = mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nomeUsuario\":\"%s\",\"senha\":\"%s\"}".formatted(nomeUsuario, senha)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(corpo, "$.token");
    }

    private String login(String nomeUsuario) throws Exception {
        return login(mvc, nomeUsuario, "123456");
    }

    private ResultActions enviar(String token, String metodo, String url, String json) throws Exception {
        var requisicao = request(HttpMethod.valueOf(metodo), url).accept(HAL);
        if (token != null) requisicao.header("Authorization", token);
        if (json != null) requisicao.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(requisicao);
    }

    private long criar(String token, String url, String json) throws Exception {
        String corpo = enviar(token, "POST", url, json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corpo, "$.id")).longValue();
    }

    /** Cadastra um usuario na empresa, como administrador, com credencial nomeUsuario / 123456. */
    private long usuario(String nomeUsuario, String perfil) throws Exception {
        long id = criar(admin, "/usuarios?empresaId=" + empresa, "{\"nome\":\"%s\",\"perfis\":[\"%s\"]}".formatted(nomeUsuario, perfil));
        criar(admin, "/credenciais?usuarioId=" + id,
                "{\"tipo\":\"USUARIO_SENHA\",\"nomeUsuario\":\"%s\",\"senha\":\"123456\"}".formatted(nomeUsuario));
        return id;
    }

    private String venda(long clienteId, long funcionarioId) {
        return "{\"clienteId\":%d,\"funcionarioId\":%d,\"mercadoriaIds\":[%d],\"servicoIds\":[%d]}"
                .formatted(clienteId, funcionarioId, mercadoria, servico);
    }

    @BeforeEach
    void preparar() throws Exception {
        admin = login("admin");
        empresa = criar(admin, "/empresas", "{\"razaoSocial\":\"Toyota servicos ltda\"}");
        gerente = usuario("gerente", "GERENTE");
        vendedor = usuario("vendedor", "VENDEDOR");
        outroVendedor = usuario("vendedor2", "VENDEDOR");
        cliente = usuario("cliente", "CLIENTE");
        outroCliente = usuario("cliente2", "CLIENTE");
        fornecedor = usuario("fornecedor", "FORNECEDOR");
        mercadoria = criar(admin, "/mercadorias?empresaId=" + empresa, "{\"nome\":\"Roda\",\"quantidade\":10,\"valor\":300}");
        servico = criar(admin, "/servicos?empresaId=" + empresa, "{\"nome\":\"Alinhamento\",\"valor\":50}");
    }

    @Test
    void loginEmiteJwtERegistraOAcesso() throws Exception {
        mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON).content("{\"nomeUsuario\":\"GERENTE\",\"senha\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Authorization", startsWith("Bearer ey")))
                .andExpect(jsonPath("$.tipo").value("Bearer"))
                .andExpect(jsonPath("$.token").value(matchesPattern("[\\w-]+\\.[\\w-]+\\.[\\w-]+")))
                .andExpect(jsonPath("$.expiracao").exists())
                .andExpect(jsonPath("$.usuarioId").value(gerente))
                .andExpect(jsonPath("$.perfis", contains("GERENTE")));
        enviar(admin, "GET", "/credenciais?usuarioId=" + gerente, null)
                .andExpect(jsonPath("$._embedded.credenciais[0].ultimoAcesso").exists());

        for (String corpo : List.of("{\"nomeUsuario\":\"gerente\",\"senha\":\"errada\"}", "{\"nomeUsuario\":\"ninguem\",\"senha\":\"123456\"}",
                "{\"nomeUsuario\":\"gerente\"}", "nao e json")) {
            mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                    .andExpect(header().doesNotExist("Authorization"))
                    .andExpect(jsonPath("$.status").value(401));
        }
    }

    @Test
    void rotasProtegidasExigemTokenValido() throws Exception {
        enviar(null, "GET", "/", null).andExpect(status().isOk())
                .andExpect(jsonPath("$._links.login.href").value(endsWith("/login")))
                .andExpect(jsonPath("$._links.empresas.href").exists());
        enviar(null, "GET", "/usuarios", null).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.detail").value(containsString("POST /login")));
        enviar(null, "POST", "/empresas", "{\"razaoSocial\":\"X\"}").andExpect(status().isUnauthorized());
        enviar("Bearer abc.def.ghi", "GET", "/usuarios", null).andExpect(status().isUnauthorized());
        enviar(admin.substring(7), "GET", "/usuarios", null).andExpect(status().isUnauthorized());
        enviar(admin.substring(0, admin.length() - 3) + "abc", "GET", "/usuarios", null).andExpect(status().isUnauthorized());

        String deOutraChave = new ProvedorJwt("outro-segredo-com-mais-de-32-caracteres!!", 60_000).proverJwt("admin").jwt();
        enviar("Bearer " + deOutraChave, "GET", "/usuarios", null).andExpect(status().isUnauthorized());
        String expirado = new ProvedorJwt(SEGREDO, 1).proverJwt("admin").jwt();
        Thread.sleep(1100);
        enviar("Bearer " + expirado, "GET", "/usuarios", null).andExpect(status().isUnauthorized());
        String valido = new ProvedorJwt(SEGREDO, 60_000).proverJwt("admin").jwt();
        enviar("Bearer " + valido, "GET", "/usuarios", null).andExpect(status().isOk());
    }

    @Test
    void credencialInativaOuUsuarioExcluidoPerdeOAcesso() throws Exception {
        String token = login("vendedor");
        enviar(token, "GET", "/usuarios/eu", null).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(vendedor));
        long credencial = ((Number) JsonPath.read(enviar(admin, "GET", "/credenciais?usuarioId=" + vendedor, null)
                .andReturn().getResponse().getContentAsString(), "$._embedded.credenciais[0].id")).longValue();
        enviar(admin, "PUT", "/credenciais/" + credencial, "{\"tipo\":\"USUARIO_SENHA\",\"nomeUsuario\":\"vendedor\",\"inativo\":true}")
                .andExpect(status().isOk());
        enviar(token, "GET", "/usuarios/eu", null).andExpect(status().isUnauthorized());
        mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON).content("{\"nomeUsuario\":\"vendedor\",\"senha\":\"123456\"}"))
                .andExpect(status().isUnauthorized());

        String tokenCliente = login("cliente2");
        enviar(admin, "DELETE", "/usuarios/" + outroCliente, null).andExpect(status().isNoContent());
        enviar(tokenCliente, "GET", "/usuarios/eu", null).andExpect(status().isUnauthorized());
    }

    @Test
    void administradorGerenciaTudoInclusiveAdministradores() throws Exception {
        long outroAdmin = criar(admin, "/usuarios", "{\"nome\":\"Segundo admin\",\"perfis\":[\"ADMINISTRADOR\"]}");
        enviar(admin, "PUT", "/usuarios/" + outroAdmin, "{\"nome\":\"Segundo admin\",\"perfis\":[\"ADMINISTRADOR\",\"GERENTE\"]}")
                .andExpect(status().isOk());
        enviar(admin, "DELETE", "/usuarios/" + outroAdmin, null).andExpect(status().isNoContent());
        long eu = ((Number) JsonPath.read(enviar(admin, "GET", "/usuarios/eu", null).andReturn().getResponse().getContentAsString(), "$.id"))
                .longValue();
        enviar(admin, "DELETE", "/usuarios/" + eu, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("pelo menos um usuario ADMINISTRADOR")));
        enviar(admin, "PUT", "/usuarios/" + eu, "{\"nome\":\"Administrador\",\"perfis\":[\"GERENTE\"]}").andExpect(status().isConflict());
        enviar(admin, "GET", "/usuarios", null).andExpect(jsonPath("$._embedded.usuarios", hasSize(7)));
        enviar(admin, "PUT", "/empresas/" + empresa, "{\"razaoSocial\":\"Toyota Brasil ltda\"}").andExpect(status().isOk());
    }

    @Test
    void gerenteGerenciaGerentesVendedoresEClientesMasNaoAdministradores() throws Exception {
        String token = login("gerente");
        long eu = ((Number) JsonPath.read(enviar(admin, "GET", "/usuarios/eu", null).andReturn().getResponse().getContentAsString(), "$.id"))
                .longValue();
        enviar(token, "POST", "/usuarios", "{\"nome\":\"Novo admin\",\"perfis\":[\"ADMINISTRADOR\"]}").andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        enviar(token, "POST", "/usuarios", "{\"nome\":\"Misto\",\"perfis\":[\"CLIENTE\",\"ADMINISTRADOR\"]}").andExpect(status().isForbidden());
        enviar(token, "GET", "/usuarios/" + eu, null).andExpect(status().isForbidden());
        enviar(token, "DELETE", "/usuarios/" + eu, null).andExpect(status().isForbidden());
        enviar(token, "PUT", "/usuarios/" + cliente, "{\"nome\":\"Cliente\",\"perfis\":[\"ADMINISTRADOR\"]}").andExpect(status().isForbidden());
        enviar(token, "GET", "/usuarios", null).andExpect(jsonPath("$._embedded.usuarios[*].id", not(hasItem((int) eu))))
                .andExpect(jsonPath("$._embedded.usuarios", hasSize(6)));

        long novoGerente = criar(token, "/usuarios?empresaId=" + empresa, "{\"nome\":\"Outro gerente\",\"perfis\":[\"GERENTE\"]}");
        long novoVendedor = criar(token, "/usuarios?empresaId=" + empresa, "{\"nome\":\"Novo vendedor\",\"perfis\":[\"VENDEDOR\"]}");
        criar(token, "/credenciais?usuarioId=" + novoVendedor, "{\"tipo\":\"USUARIO_SENHA\",\"nomeUsuario\":\"novo\",\"senha\":\"abcdef\"}");
        criar(token, "/telefones?usuarioId=" + cliente, "{\"ddd\":\"11\",\"numero\":\"988887777\"}");
        enviar(token, "PUT", "/usuarios/" + vendedor, "{\"nome\":\"Vendedor\",\"perfis\":[\"VENDEDOR\",\"CLIENTE\"]}").andExpect(status().isOk());
        enviar(token, "DELETE", "/usuarios/" + novoGerente, null).andExpect(status().isNoContent());
        login(mvc, "novo", "abcdef");

        criar(token, "/mercadorias?empresaId=" + empresa, "{\"nome\":\"Pastilha\",\"quantidade\":5,\"valor\":120}");
        enviar(token, "PUT", "/servicos/" + servico, "{\"nome\":\"Alinhamento\",\"valor\":60}").andExpect(status().isOk());
        long venda = criar(token, "/vendas?empresaId=" + empresa, venda(cliente, outroVendedor));
        enviar(token, "PUT", "/vendas/" + venda, venda(outroCliente, vendedor)).andExpect(status().isOk());
        enviar(token, "DELETE", "/vendas/" + venda, null).andExpect(status().isNoContent());

        enviar(token, "GET", "/empresas/" + empresa, null).andExpect(status().isOk());
        enviar(token, "POST", "/empresas", "{\"razaoSocial\":\"X\"}").andExpect(status().isForbidden());
        enviar(token, "DELETE", "/empresas/" + empresa, null).andExpect(status().isForbidden());
        enviar(token, "POST", "/telefones?empresaId=" + empresa, "{\"ddd\":\"11\",\"numero\":\"30304040\"}").andExpect(status().isForbidden());
    }

    @Test
    void vendedorGerenciaClientesLeCatalogoERegistraSuasVendas() throws Exception {
        String token = login("vendedor");
        long novoCliente = criar(token, "/usuarios?empresaId=" + empresa, "{\"nome\":\"Novo cliente\",\"perfis\":[\"CLIENTE\"]}");
        criar(token, "/credenciais?usuarioId=" + novoCliente, "{\"tipo\":\"USUARIO_SENHA\",\"nomeUsuario\":\"novocliente\",\"senha\":\"abcdef\"}");
        criar(token, "/documentos?usuarioId=" + novoCliente, "{\"tipo\":\"CPF\",\"numero\":\"11122233344\",\"dataEmissao\":\"2020-01-01\"}");
        long veiculo = criar(token, "/veiculos?proprietarioId=" + novoCliente, "{\"tipo\":\"SUV\",\"modelo\":\"Corolla Cross\",\"placa\":\"ABC1D23\"}");
        enviar(token, "PUT", "/usuarios/" + cliente, "{\"nome\":\"Cliente renomeado\",\"perfis\":[\"CLIENTE\"]}").andExpect(status().isOk());

        enviar(token, "POST", "/usuarios", "{\"nome\":\"X\",\"perfis\":[\"VENDEDOR\"]}").andExpect(status().isForbidden());
        enviar(token, "PUT", "/usuarios/" + cliente, "{\"nome\":\"X\",\"perfis\":[\"CLIENTE\",\"VENDEDOR\"]}").andExpect(status().isForbidden());
        enviar(token, "GET", "/usuarios/" + gerente, null).andExpect(status().isForbidden());
        enviar(token, "DELETE", "/usuarios/" + outroVendedor, null).andExpect(status().isForbidden());
        enviar(token, "POST", "/telefones?usuarioId=" + gerente, "{\"ddd\":\"11\",\"numero\":\"988887777\"}").andExpect(status().isForbidden());
        enviar(token, "GET", "/credenciais?usuarioId=" + gerente, null).andExpect(status().isForbidden());
        enviar(token, "GET", "/usuarios", null)
                .andExpect(jsonPath("$._embedded.usuarios[*].id", containsInAnyOrder((int) vendedor, (int) cliente, (int) outroCliente, (int) novoCliente)));

        enviar(token, "GET", "/mercadorias", null).andExpect(status().isOk()).andExpect(jsonPath("$._embedded.mercadorias", hasSize(1)));
        enviar(token, "GET", "/servicos/" + servico, null).andExpect(status().isOk());
        enviar(token, "POST", "/mercadorias?empresaId=" + empresa, "{\"nome\":\"X\",\"quantidade\":1,\"valor\":1}").andExpect(status().isForbidden());
        enviar(token, "PUT", "/servicos/" + servico, "{\"nome\":\"X\",\"valor\":1}").andExpect(status().isForbidden());
        enviar(token, "DELETE", "/mercadorias/" + mercadoria, null).andExpect(status().isForbidden());

        long minha = criar(token, "/vendas?empresaId=" + empresa,
                "{\"clienteId\":%d,\"funcionarioId\":%d,\"veiculoId\":%d,\"servicoIds\":[%d]}".formatted(novoCliente, vendedor, veiculo, servico));
        enviar(token, "POST", "/vendas?empresaId=" + empresa, venda(cliente, outroVendedor)).andExpect(status().isForbidden());
        long alheia = criar(admin, "/vendas?empresaId=" + empresa, venda(cliente, outroVendedor));
        enviar(token, "GET", "/vendas/" + minha, null).andExpect(status().isOk()).andExpect(jsonPath("$.valorTotal").value(50.0));
        enviar(token, "GET", "/vendas/" + alheia, null).andExpect(status().isForbidden());
        enviar(token, "GET", "/vendas", null).andExpect(jsonPath("$._embedded.vendas[*].id", contains((int) minha)));
        enviar(token, "PUT", "/vendas/" + minha, venda(novoCliente, vendedor)).andExpect(status().isForbidden());
        enviar(token, "DELETE", "/vendas/" + minha, null).andExpect(status().isForbidden());
    }

    @Test
    void clienteLeSomenteOProprioCadastroESuasCompras() throws Exception {
        long minha = criar(admin, "/vendas?empresaId=" + empresa, venda(cliente, vendedor));
        long alheia = criar(admin, "/vendas?empresaId=" + empresa, venda(outroCliente, vendedor));
        criar(admin, "/telefones?usuarioId=" + cliente, "{\"ddd\":\"12\",\"numero\":\"988887777\"}");
        criar(admin, "/telefones?usuarioId=" + outroCliente, "{\"ddd\":\"12\",\"numero\":\"977776666\"}");
        String token = login("cliente");

        enviar(token, "GET", "/usuarios/eu", null).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(cliente));
        enviar(token, "GET", "/usuarios/" + cliente, null).andExpect(status().isOk());
        enviar(token, "GET", "/usuarios/" + outroCliente, null).andExpect(status().isForbidden());
        enviar(token, "GET", "/usuarios", null).andExpect(jsonPath("$._embedded.usuarios[*].id", contains((int) cliente)));
        enviar(token, "GET", "/telefones", null).andExpect(jsonPath("$._embedded.telefones[*].ddd", contains("12")))
                .andExpect(jsonPath("$._embedded.telefones", hasSize(1)));
        String credenciais = enviar(token, "GET", "/credenciais?usuarioId=" + cliente, null).andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded.credenciais[0].nomeUsuario").value("cliente"))
                .andReturn().getResponse().getContentAsString();
        assertThat(credenciais).doesNotContain("senha");

        enviar(token, "GET", "/vendas", null).andExpect(jsonPath("$._embedded.vendas[*].id", contains((int) minha)));
        enviar(token, "GET", "/vendas?clienteId=" + cliente, null).andExpect(jsonPath("$._embedded.vendas", hasSize(1)));
        enviar(token, "GET", "/vendas/" + minha, null).andExpect(status().isOk());
        enviar(token, "GET", "/vendas/" + alheia, null).andExpect(status().isForbidden());

        enviar(token, "PUT", "/usuarios/" + cliente, "{\"nome\":\"Eu\",\"perfis\":[\"CLIENTE\"]}").andExpect(status().isForbidden());
        enviar(token, "POST", "/telefones?usuarioId=" + cliente, "{\"ddd\":\"11\",\"numero\":\"988887777\"}").andExpect(status().isForbidden());
        enviar(token, "POST", "/usuarios", "{\"nome\":\"X\",\"perfis\":[\"CLIENTE\"]}").andExpect(status().isForbidden());
        enviar(token, "POST", "/vendas?empresaId=" + empresa, venda(cliente, vendedor)).andExpect(status().isForbidden());
        enviar(token, "GET", "/mercadorias", null).andExpect(status().isForbidden());
        enviar(token, "GET", "/servicos/" + servico, null).andExpect(status().isForbidden());
        enviar(token, "GET", "/empresas", null).andExpect(status().isForbidden());

        String tokenFornecedor = login("fornecedor");
        enviar(tokenFornecedor, "GET", "/usuarios/eu", null).andExpect(jsonPath("$.id").value(fornecedor));
        enviar(tokenFornecedor, "GET", "/mercadorias", null).andExpect(status().isForbidden());
        enviar(tokenFornecedor, "GET", "/vendas", null).andExpect(jsonPath("$._embedded.vendas").doesNotExist());
    }
}
