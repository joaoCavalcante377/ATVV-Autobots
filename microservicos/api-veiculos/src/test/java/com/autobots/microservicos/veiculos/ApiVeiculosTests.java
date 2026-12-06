package com.autobots.microservicos.veiculos;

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

/** O servico de veiculos compoe as respostas da api-vendas e da api-clientes, sem acessar o automanager. */
@SpringBootTest(properties = "automanager.jwt.segredo=" + TokensTeste.SEGREDO)
@AutoConfigureMockMvc
class ApiVeiculosTests {
    static final ServidorFalso API_VENDAS = new ServidorFalso();
    static final ServidorFalso API_CLIENTES = new ServidorFalso();
    static final ServidorFalso AUTOMANAGER = new ServidorFalso();
    static final String TOKEN = TokensTeste.token("teresagerente", 2, "GERENTE");
    static final String EMPRESA = "{\"id\":1,\"razaoSocial\":\"Car service toyota ltda\"}";
    static final String VENDAS = """
            {"empresa":%s,"quantidadeVendas":4,"vendas":[
              {"id":1,"identificacao":"A1","cadastro":"2026-03-10T09:00:00-03:00","cliente":{"id":7,"nome":"Dom Pedro"},
               "veiculo":{"id":1,"placa":"ABC-0000","modelo":"corolla-cross","tipo":"SUV"},"valorTotal":400.00},
              {"id":2,"identificacao":"A2","cadastro":"2026-03-20T15:00:00-03:00","cliente":{"id":7,"nome":"Dom Pedro"},
               "veiculo":{"id":1,"placa":"ABC-0000","modelo":"corolla-cross","tipo":"SUV"},"valorTotal":380.00},
              {"id":3,"identificacao":"A3","cadastro":"2026-03-15T11:00:00-03:00","cliente":{"id":8,"nome":"Ana"},
               "veiculo":{"id":2,"placa":"XYZ1A23","modelo":"etios","tipo":"HATCH"},"valorTotal":50.00},
              {"id":4,"identificacao":"A4","cadastro":"2026-03-25T11:00:00-03:00","cliente":{"id":8,"nome":"Ana"},"valorTotal":10.00}
            ]}""".formatted(EMPRESA);
    static final String CLIENTES = """
            {"empresa":%s,"total":1,"clientes":[
              {"id":7,"nome":"Pedro Alcantara","nomeSocial":"Dom Pedro","perfis":["CLIENTE"],
               "telefones":[{"id":3,"ddd":"011","numero":"9854633728"}],"emails":[{"id":6,"endereco":"a@a.com"}],"documentos":[]}
            ]}""".formatted(EMPRESA);

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registro) {
        registro.add("microservicos.vendas.url", API_VENDAS::url);
        registro.add("microservicos.clientes.url", API_CLIENTES::url);
        registro.add("automanager.url", AUTOMANAGER::url);
    }

    @AfterAll
    static void encerrar() {
        API_VENDAS.close();
        API_CLIENTES.close();
        AUTOMANAGER.close();
    }

    @BeforeEach
    void preparar() {
        API_VENDAS.limpar();
        API_CLIENTES.limpar();
        AUTOMANAGER.limpar();
        API_VENDAS.responder("/empresas/1/vendas", VENDAS).responder("/empresas/1/vendas?inicio=2026-03-01&fim=2026-03-31", VENDAS);
        API_CLIENTES.responder("/empresas/1/clientes", CLIENTES);
    }

    @Test
    void veiculosAtendidosComProprietarioEAtendimentos() throws Exception {
        mvc.perform(get("/empresas/1/veiculos").header("Authorization", TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.empresa.razaoSocial").value("Car service toyota ltda"))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.veiculos[*].placa", contains("ABC-0000", "XYZ1A23")))
                .andExpect(jsonPath("$.veiculos[0].tipo").value("SUV"))
                .andExpect(jsonPath("$.veiculos[0].quantidadeAtendimentos").value(2))
                .andExpect(jsonPath("$.veiculos[0].primeiroAtendimento").value(startsWith("2026-03-10T09:00")))
                .andExpect(jsonPath("$.veiculos[0].ultimoAtendimento").value(startsWith("2026-03-20T15:00")))
                .andExpect(jsonPath("$.veiculos[0].valorTotal").value(780.0))
                .andExpect(jsonPath("$.veiculos[0].atendimentos[*].identificacao", contains("A1", "A2")))
                .andExpect(jsonPath("$.veiculos[0].proprietario.nomeSocial").value("Dom Pedro"))
                .andExpect(jsonPath("$.veiculos[0].proprietario.telefones[0].numero").value("9854633728"))
                .andExpect(jsonPath("$.veiculos[1].proprietario.id").value(8))
                .andExpect(jsonPath("$.veiculos[1].proprietario.nome").value("Ana"))
                .andExpect(jsonPath("$.veiculos[1].proprietario.telefones").doesNotExist());
        assertThat(API_VENDAS.recebidas()).singleElement().satisfies(r -> assertThat(r.autorizacao()).isEqualTo(TOKEN));
        assertThat(API_CLIENTES.recebidas()).singleElement().satisfies(r -> assertThat(r.autorizacao()).isEqualTo(TOKEN));
        assertThat(AUTOMANAGER.recebidas()).isEmpty();
    }

    @Test
    void repassaOPeriodoParaAApiDeVendas() throws Exception {
        mvc.perform(get("/empresas/1/veiculos?inicio=2026-03-01&fim=2026-03-31").header("Authorization", TOKEN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.periodo.inicio").value("2026-03-01"));
        assertThat(API_VENDAS.recebidas()).extracting(ServidorFalso.Requisicao::rota)
                .containsExactly("/empresas/1/vendas?inicio=2026-03-01&fim=2026-03-31");
    }

    @Test
    void semVeiculosNaoConsultaClientes() throws Exception {
        API_VENDAS.responder("/empresas/1/vendas", "{\"empresa\":" + EMPRESA + ",\"vendas\":[]}");
        mvc.perform(get("/empresas/1/veiculos").header("Authorization", TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0)).andExpect(jsonPath("$.veiculos", hasSize(0)));
        assertThat(API_CLIENTES.recebidas()).isEmpty();
    }

    @Test
    void errosDosOutrosMicroservicos() throws Exception {
        API_VENDAS.responder("/empresas/9/vendas", 404, "{\"status\":404,\"detail\":\"Empresa nao encontrada\"}");
        mvc.perform(get("/empresas/9/veiculos").header("Authorization", TOKEN)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.servico").value("api-vendas"));
        API_CLIENTES.responder("/empresas/1/clientes", 503, "{\"status\":503,\"detail\":\"O servico automanager nao respondeu\"}");
        mvc.perform(get("/empresas/1/veiculos").header("Authorization", TOKEN)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("O servico automanager nao respondeu"))
                .andExpect(jsonPath("$.servico").value("api-clientes"));
        API_CLIENTES.responder("/empresas/1/clientes", 500, "{\"status\":500}");
        mvc.perform(get("/empresas/1/veiculos").header("Authorization", TOKEN)).andExpect(status().isBadGateway());
        mvc.perform(get("/empresas/1/veiculos?inicio=2026-05-01&fim=2026-04-01").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/empresas/1/veiculos").header("Authorization", TokensTeste.token("c", 7, "CLIENTE")))
                .andExpect(status().isForbidden());
    }
}
