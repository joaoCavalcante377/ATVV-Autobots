package com.autobots.microservicos.vendas;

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
class ApiVendasTests {
    static final ServidorFalso AUTOMANAGER = new ServidorFalso();
    static final String TOKEN = TokensTeste.token("admin", 1, "ADMINISTRADOR");
    static final String VENDAS = """
            {"_embedded":{"vendas":[
              {"id":2,"identificacao":"1234698749","cadastro":"2026-03-20T15:00:00.000-03:00",
               "cliente":{"id":7,"nome":"Dom Pedro cliente"},"funcionario":{"id":3,"nome":"Dom Pedro vendedor"},
               "veiculo":{"id":1,"placa":"ABC-0000","modelo":"corolla-cross","tipo":"SUV"},
               "mercadorias":[{"id":1,"nome":"Roda de liga leve","valor":300.00}],
               "servicos":[{"id":1,"nome":"Troca de rodas","valor":50.00},{"id":3,"nome":"Balanceamento","valor":30.00}],
               "valorTotal":380.00,"_links":{"self":{"href":"http://automanager/vendas/2"}}},
              {"id":1,"identificacao":"1234698745","cadastro":"2026-03-10T09:00:00.000-03:00",
               "cliente":{"id":7,"nome":"Dom Pedro cliente"},"funcionario":{"id":3,"nome":"Dom Pedro vendedor"},
               "mercadorias":[{"id":1,"nome":"Roda de liga leve","valor":300.00}],
               "servicos":[{"id":1,"nome":"Troca de rodas","valor":50.00},{"id":2,"nome":"Alinhamento","valor":50.00}],
               "valorTotal":400.00}
            ]}}""";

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
                .responder("/vendas?empresaId=1&inicio=2026-03-01&fim=2026-03-31", VENDAS)
                .responder("/vendas?empresaId=1", VENDAS)
                .responder("/vendas?empresaId=1&inicio=2026-04-01", "{\"_links\":{}}");
    }

    @Test
    void vendasDoPeriodoComResumoDosItensVendidos() throws Exception {
        mvc.perform(get("/empresas/1/vendas?inicio=2026-03-01&fim=2026-03-31").header("Authorization", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.empresa.razaoSocial").value("Car service toyota ltda"))
                .andExpect(jsonPath("$.periodo.inicio").value("2026-03-01"))
                .andExpect(jsonPath("$.periodo.fim").value("2026-03-31"))
                .andExpect(jsonPath("$.quantidadeVendas").value(2))
                .andExpect(jsonPath("$.valorTotal").value(780.0))
                .andExpect(jsonPath("$.vendas[*].identificacao", contains("1234698745", "1234698749")))
                .andExpect(jsonPath("$.vendas[1].veiculo.tipo").value("SUV"))
                .andExpect(jsonPath("$.vendas[0].veiculo").doesNotExist())
                .andExpect(jsonPath("$.vendas[0].funcionario.nome").value("Dom Pedro vendedor"))
                .andExpect(jsonPath("$.itensVendidos.mercadorias", hasSize(1)))
                .andExpect(jsonPath("$.itensVendidos.mercadorias[0].quantidade").value(2))
                .andExpect(jsonPath("$.itensVendidos.mercadorias[0].valorTotal").value(600.0))
                .andExpect(jsonPath("$.itensVendidos.servicos[*].nome", contains("Troca de rodas", "Alinhamento", "Balanceamento")))
                .andExpect(jsonPath("$.itensVendidos.servicos[0].quantidade").value(2))
                .andExpect(jsonPath("$.itensVendidos.servicos[0].valorTotal").value(100.0));
        assertThat(AUTOMANAGER.recebidas()).extracting(ServidorFalso.Requisicao::autorizacao).containsOnly(TOKEN);
    }

    @Test
    void periodoOpcionalEPeriodoSemVendas() throws Exception {
        mvc.perform(get("/empresas/1/vendas").header("Authorization", TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.periodo.inicio").doesNotExist()).andExpect(jsonPath("$.quantidadeVendas").value(2));
        mvc.perform(get("/empresas/1/vendas?inicio=2026-04-01").header("Authorization", TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeVendas").value(0)).andExpect(jsonPath("$.valorTotal").value(0))
                .andExpect(jsonPath("$.itensVendidos.mercadorias", hasSize(0)));
    }

    @Test
    void periodoInvalido() throws Exception {
        mvc.perform(get("/empresas/1/vendas?inicio=2026-05-01&fim=2026-04-01").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("inicio do periodo")));
        mvc.perform(get("/empresas/1/vendas?inicio=01/05/2026").header("Authorization", TOKEN)).andExpect(status().isBadRequest());
        assertThat(AUTOMANAGER.recebidas()).isEmpty();
    }

    @Test
    void protegidoPorJwt() throws Exception {
        mvc.perform(get("/empresas/1/vendas")).andExpect(status().isUnauthorized());
        mvc.perform(get("/empresas/1/vendas").header("Authorization", TokensTeste.token("v", 3, "VENDEDOR")))
                .andExpect(status().isForbidden());
    }
}
