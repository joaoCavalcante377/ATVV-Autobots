package com.autobots.microservicos.funcionarios;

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

@SpringBootTest(properties = "automanager.jwt.segredo=" + TokensTeste.SEGREDO)
@AutoConfigureMockMvc
class ApiFuncionariosTests {
    static final ServidorFalso AUTOMANAGER = new ServidorFalso();
    static final String TOKEN = TokensTeste.token("admin", 1, "ADMINISTRADOR");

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
        AUTOMANAGER.responder("/empresas/1", "{\"id\":1,\"razaoSocial\":\"Car service toyota ltda\"}")
                .responder("/usuarios?empresaId=1&perfil=GERENTE", """
                        {"_embedded":{"usuarios":[
                          {"id":2,"nome":"Teresa Cristina","perfis":["GERENTE"],"documentos":[{"id":1,"tipo":"RG","numero":"123"}],
                           "telefones":[{"id":1,"ddd":"011","numero":"999"}],"emails":[],"endereco":null},
                          {"id":5,"nome":"Bia Gerente e Vendedora","perfis":["GERENTE","VENDEDOR"],"documentos":[],"telefones":[],"emails":[]}
                        ]}}""")
                .responder("/usuarios?empresaId=1&perfil=VENDEDOR", """
                        {"_embedded":{"usuarios":[
                          {"id":3,"nome":"Dom Pedro","perfis":["VENDEDOR"],"documentos":[],"telefones":[],"emails":[]},
                          {"id":5,"nome":"Bia Gerente e Vendedora","perfis":["GERENTE","VENDEDOR"],"documentos":[],"telefones":[],"emails":[]}
                        ]}}""");
    }

    @Test
    void listaGerentesEVendedoresSemRepetir() throws Exception {
        mvc.perform(get("/empresas/1/funcionarios").header("Authorization", TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.empresa.razaoSocial").value("Car service toyota ltda"))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.funcionarios[*].nome", contains("Bia Gerente e Vendedora", "Dom Pedro", "Teresa Cristina")))
                .andExpect(jsonPath("$.funcionarios[0].perfis", containsInAnyOrder("GERENTE", "VENDEDOR")))
                .andExpect(jsonPath("$.funcionarios[2].documentos[0].tipo").value("RG"))
                .andExpect(jsonPath("$.funcionarios[2].telefones[0].numero").value("999"));
        assertThat(AUTOMANAGER.recebidas()).allSatisfy(r -> assertThat(r.autorizacao()).isEqualTo(TOKEN));
    }

    @Test
    void filtraPorPerfil() throws Exception {
        mvc.perform(get("/empresas/1/funcionarios?perfil=vendedor").header("Authorization", TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.funcionarios[*].id", contains(5, 3)));
        assertThat(AUTOMANAGER.recebidas()).noneMatch(r -> r.rota().contains("GERENTE"));
        mvc.perform(get("/empresas/1/funcionarios?perfil=CLIENTE").header("Authorization", TOKEN)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("perfil deve ser GERENTE ou VENDEDOR"));
    }

    @Test
    void protegidoPorJwt() throws Exception {
        mvc.perform(get("/empresas/1/funcionarios")).andExpect(status().isUnauthorized());
        mvc.perform(get("/empresas/1/funcionarios").header("Authorization", TokensTeste.token("v", 3, "VENDEDOR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/empresas/1/funcionarios").header("Authorization", TokensTeste.token("g", 2, "GERENTE")))
                .andExpect(status().isOk());
    }
}
