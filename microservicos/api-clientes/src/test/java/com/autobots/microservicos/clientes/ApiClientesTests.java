package com.autobots.microservicos.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import com.autobots.microservicos.comum.teste.ServidorFalso;
import com.autobots.microservicos.comum.teste.TokensTeste;

/** Clientes por empresa e, por ser o primeiro servico, a seguranca JWT compartilhada por todos os micro-servicos. */
@SpringBootTest(properties = "automanager.jwt.segredo=" + TokensTeste.SEGREDO)
@AutoConfigureMockMvc
class ApiClientesTests {
    static final ServidorFalso AUTOMANAGER = new ServidorFalso();
    static final String EMPRESA = """
            {"id":1,"razaoSocial":"Car service toyota ltda","nomeFantasia":"Car service","cadastro":"2026-12-01T10:00:00.000-03:00",
             "telefones":[],"_links":{"self":{"href":"http://automanager/empresas/1"}}}""";
    static final String CLIENTES = """
            {"_embedded":{"usuarios":[
              {"id":7,"nome":"Pedro Alcantara","nomeSocial":"Dom Pedro","perfis":["CLIENTE"],
               "telefones":[{"id":3,"ddd":"011","numero":"9854633728"}],
               "endereco":{"id":4,"estado":"SP","cidade":"Sao Paulo","bairro":"Jardins","rua":"Av. Sao Gabriel","numero":"00","codigoPostal":"01435-001"},
               "documentos":[{"id":5,"tipo":"CPF","numero":"856473819229","dataEmissao":"2020-01-10"}],
               "emails":[{"id":6,"endereco":"a@a.com"}],
               "_links":{"self":{"href":"http://automanager/usuarios/7"}}},
              {"id":8,"nome":"Ana Cliente","perfis":["CLIENTE"],"telefones":[],"documentos":[],"emails":[]}
            ]},"_links":{"self":{"href":"http://automanager/usuarios?empresaId=1&perfil=CLIENTE"}}}""";

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registro) {
        registro.add("automanager.url", AUTOMANAGER::url);
    }

    @AfterAll
    static void encerrar() {
        AUTOMANAGER.close();
    }

    @BeforeEach
    void preparar() {
        AUTOMANAGER.limpar();
        AUTOMANAGER.responder("/empresas/1", EMPRESA).responder("/usuarios?empresaId=1&perfil=CLIENTE", CLIENTES);
    }

    @Test
    void listaOsClientesDaEmpresaComCadastroCompletoERepassaOToken() throws Exception {
        String token = TokensTeste.token("teresagerente", 2, "GERENTE");
        mvc.perform(get("/empresas/1/clientes").header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.empresa.id").value(1))
                .andExpect(jsonPath("$.empresa.razaoSocial").value("Car service toyota ltda"))
                .andExpect(jsonPath("$.empresa._links").doesNotExist())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.clientes[*].nome", contains("Ana Cliente", "Pedro Alcantara")))
                .andExpect(jsonPath("$.clientes[1].nomeSocial").value("Dom Pedro"))
                .andExpect(jsonPath("$.clientes[1].documentos[0].tipo").value("CPF"))
                .andExpect(jsonPath("$.clientes[1].documentos[0].dataEmissao").value("2020-01-10"))
                .andExpect(jsonPath("$.clientes[1].telefones[0].numero").value("9854633728"))
                .andExpect(jsonPath("$.clientes[1].emails[0].endereco").value("a@a.com"))
                .andExpect(jsonPath("$.clientes[1].endereco.cidade").value("Sao Paulo"))
                .andExpect(jsonPath("$.clientes[1]._links").doesNotExist());
        assertThat(AUTOMANAGER.recebidas()).hasSize(2).allSatisfy(r -> assertThat(r.autorizacao()).isEqualTo(token));
    }

    @Test
    void exigeTokenValidoDoAutomanager() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(jsonPath("$.servico").value("api-clientes"))
                .andExpect(jsonPath("$.rotas[0]").value("GET /empresas/{empresaId}/clientes"));
        mvc.perform(get("/empresas/1/clientes")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value(containsString("POST /login")));
        mvc.perform(get("/empresas/1/clientes").header("Authorization", "Bearer abc.def.ghi")).andExpect(status().isUnauthorized());
        String outraChave = TokensTeste.token("outro-segredo-com-mais-de-32-caracteres!!", 60_000, "admin", 1, "ADMINISTRADOR");
        mvc.perform(get("/empresas/1/clientes").header("Authorization", outraChave)).andExpect(status().isUnauthorized());
        String expirado = TokensTeste.token(TokensTeste.SEGREDO, -1_000, "admin", 1, "ADMINISTRADOR");
        mvc.perform(get("/empresas/1/clientes").header("Authorization", expirado)).andExpect(status().isUnauthorized());
        String adulterado = TokensTeste.token("admin", 1, "ADMINISTRADOR");
        adulterado = adulterado.substring(0, adulterado.length() - 3) + "abc";
        mvc.perform(get("/empresas/1/clientes").header("Authorization", adulterado)).andExpect(status().isUnauthorized());
        assertThat(AUTOMANAGER.recebidas()).isEmpty();
    }

    @Test
    void somenteAdministradorEGerentePodemConsultar() throws Exception {
        mvc.perform(get("/empresas/1/clientes").header("Authorization", TokensTeste.token("admin", 1, "ADMINISTRADOR")))
                .andExpect(status().isOk());
        mvc.perform(get("/empresas/1/clientes").header("Authorization", TokensTeste.token("dompedrovendedor", 3, "VENDEDOR")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value(containsString("ADMINISTRADOR, GERENTE")));
        mvc.perform(get("/empresas/1/clientes").header("Authorization", TokensTeste.token("dompedrocliente", 7, "CLIENTE")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/empresas/1/clientes").header("Authorization", TokensTeste.token("semperfil", 9)))
                .andExpect(status().isForbidden());
    }

    @Test
    void repassaErrosDoAutomanager() throws Exception {
        String token = TokensTeste.token("admin", 1, "ADMINISTRADOR");
        AUTOMANAGER.responder("/empresas/99", 404, "{\"status\":404,\"detail\":\"Empresa nao encontrada\"}");
        mvc.perform(get("/empresas/99/clientes").header("Authorization", token)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Empresa nao encontrada"))
                .andExpect(jsonPath("$.servico").value("automanager"));
        AUTOMANAGER.responder("/empresas/2", EMPRESA.replace("\"id\":1", "\"id\":2"))
                .responder("/usuarios?empresaId=2&perfil=CLIENTE", "{\"_links\":{}}");
        mvc.perform(get("/empresas/2/clientes").header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0)).andExpect(jsonPath("$.clientes", hasSize(0)));
        AUTOMANAGER.responder("/empresas/3", 500, "{\"status\":500}");
        mvc.perform(get("/empresas/3/clientes").header("Authorization", token)).andExpect(status().isBadGateway());
        AUTOMANAGER.responder("/empresas/4", 401, "{\"status\":401,\"detail\":\"Token invalido\"}");
        mvc.perform(get("/empresas/4/clientes").header("Authorization", token)).andExpect(status().isUnauthorized());
        mvc.perform(get("/empresas/abc/clientes").header("Authorization", token)).andExpect(status().isBadRequest());
    }
}
