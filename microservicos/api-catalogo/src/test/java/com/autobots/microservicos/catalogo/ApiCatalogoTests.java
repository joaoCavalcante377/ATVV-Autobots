package com.autobots.microservicos.catalogo;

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
class ApiCatalogoTests {
    static final ServidorFalso AUTOMANAGER = new ServidorFalso();
    static final String TOKEN = TokensTeste.token("teresagerente", 2, "GERENTE");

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
                .responder("/mercadorias?empresaId=1", """
                        {"_embedded":{"mercadorias":[
                          {"id":1,"nome":"Roda de liga leve","descricao":"Roda original","quantidade":30,"valor":300.00,
                           "cadastro":"2026-12-01T10:00:00.000-03:00","fabricacao":"2026-09-01","validade":"2099-09-01",
                           "_links":{"self":{"href":"http://automanager/mercadorias/1"},"fornecedor":{"href":"http://automanager/usuarios/4"}}},
                          {"id":2,"nome":"Pastilha de freio","quantidade":0,"valor":120.50,"cadastro":"2026-12-01T10:00:00.000-03:00"},
                          {"id":3,"nome":"Aditivo de radiador","quantidade":5,"valor":40,"cadastro":"2026-12-01T10:00:00.000-03:00",
                           "validade":"2020-01-01"}
                        ]}}""")
                .responder("/servicos?empresaId=1", """
                        {"_embedded":{"servicos":[
                          {"id":2,"nome":"Troca de rodas","descricao":"Troca das rodas","valor":50.00,"cadastro":"2026-12-01T10:00:00.000-03:00"},
                          {"id":1,"nome":"Alinhamento de rodas","valor":50.00,"cadastro":"2026-12-01T10:00:00.000-03:00"}
                        ]}}""");
    }

    @Test
    void listaSomenteMercadoriasDisponiveisEOsServicos() throws Exception {
        mvc.perform(get("/empresas/1/catalogo").header("Authorization", TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.empresa.id").value(1))
                .andExpect(jsonPath("$.data").exists())
                .andExpect(jsonPath("$.totalMercadorias").value(1))
                .andExpect(jsonPath("$.mercadorias[0].nome").value("Roda de liga leve"))
                .andExpect(jsonPath("$.mercadorias[0].descricao").value("Roda original"))
                .andExpect(jsonPath("$.mercadorias[0].valor").value(300.0))
                .andExpect(jsonPath("$.mercadorias[0].quantidade").value(30))
                .andExpect(jsonPath("$.mercadorias[0].cadastro").value(startsWith("2026-12-01T10:00")))
                .andExpect(jsonPath("$.mercadorias[0].validade").value("2099-09-01"))
                .andExpect(jsonPath("$.mercadorias[0].fornecedorId").value(4))
                .andExpect(jsonPath("$.mercadorias[0].disponivel").value(true))
                .andExpect(jsonPath("$.totalServicos").value(2))
                .andExpect(jsonPath("$.servicos[*].nome", contains("Alinhamento de rodas", "Troca de rodas")))
                .andExpect(jsonPath("$.servicos[0].cadastro").exists());
    }

    @Test
    void comTodasIncluiSemEstoqueEVencidas() throws Exception {
        mvc.perform(get("/empresas/1/catalogo?todas=true").header("Authorization", TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMercadorias").value(3))
                .andExpect(jsonPath("$.mercadorias[*].nome", contains("Aditivo de radiador", "Pastilha de freio", "Roda de liga leve")))
                .andExpect(jsonPath("$.mercadorias[*].disponivel", contains(false, false, true)))
                .andExpect(jsonPath("$.mercadorias[1].fornecedorId").doesNotExist());
    }

    @Test
    void empresaInexistenteEPerfilSemPermissao() throws Exception {
        AUTOMANAGER.responder("/empresas/9", 404, "{\"detail\":\"Empresa nao encontrada\"}");
        mvc.perform(get("/empresas/9/catalogo").header("Authorization", TOKEN)).andExpect(status().isNotFound());
        mvc.perform(get("/empresas/1/catalogo").header("Authorization", TokensTeste.token("c", 7, "CLIENTE")))
                .andExpect(status().isForbidden());
    }
}
