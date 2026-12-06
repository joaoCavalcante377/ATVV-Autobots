package com.autobots.automanager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import com.jayway.jsonpath.JsonPath;

/**
 * Mudancas da ATVV no automanager, usadas pelos micro-servicos: perfis no token, periodo nas vendas, data de cadastro
 * dos servicos e tipo do veiculo na venda.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class IntegracaoTests {
    private static final MediaType HAL = MediaType.parseMediaType("application/hal+json");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    private String token;
    private long empresa;
    private long cliente;
    private long vendedor;

    private ResultActions enviar(String metodo, String url, String json) throws Exception {
        var requisicao = request(HttpMethod.valueOf(metodo), url).accept(HAL).header("Authorization", token);
        if (json != null) requisicao.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(requisicao);
    }

    private long criar(String url, String json) throws Exception {
        String corpo = enviar("POST", url, json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corpo, "$.id")).longValue();
    }

    @BeforeEach
    void preparar() throws Exception {
        token = SegurancaTests.login(mvc, "admin", "123456");
        empresa = criar("/empresas", "{\"razaoSocial\":\"Toyota servicos ltda\"}");
        cliente = criar("/usuarios?empresaId=" + empresa, "{\"nome\":\"Ana Cliente\",\"perfis\":[\"CLIENTE\"]}");
        vendedor = criar("/usuarios?empresaId=" + empresa, "{\"nome\":\"Bruno Vendedor\",\"perfis\":[\"VENDEDOR\"]}");
    }

    @Test
    @SuppressWarnings("unchecked")
    void tokenLevaIdEPerfisDoUsuario() throws Exception {
        String carga = new String(Base64.getUrlDecoder().decode(token.substring(7).split("\\.")[1]), StandardCharsets.UTF_8);
        assertThat((String) JsonPath.read(carga, "$.sub")).isEqualTo("admin");
        assertThat(((Number) JsonPath.read(carga, "$.uid")).longValue()).isPositive();
        assertThat((List<String>) JsonPath.read(carga, "$.perfis")).containsExactly("ADMINISTRADOR");
    }

    @Test
    void vendasFiltradasPorPeriodo() throws Exception {
        long veiculo = criar("/veiculos?proprietarioId=" + cliente, "{\"tipo\":\"SUV\",\"modelo\":\"Corolla Cross\",\"placa\":\"ABC1D23\"}");
        long servico = criar("/servicos?empresaId=" + empresa, "{\"nome\":\"Alinhamento\",\"valor\":50}");
        String corpo = "{\"identificacao\":\"%s\",\"clienteId\":%d,\"funcionarioId\":%d,\"veiculoId\":%d,\"servicoIds\":[%d]}";
        long antiga = criar("/vendas?empresaId=" + empresa, corpo.formatted("V-ANTIGA", cliente, vendedor, veiculo, servico));
        long recente = criar("/vendas?empresaId=" + empresa, corpo.formatted("V-RECENTE", cliente, vendedor, veiculo, servico));
        jdbc.update("update venda set cadastro = timestamp '2026-03-15 23:30:00' where id = ?", antiga);
        jdbc.update("update venda set cadastro = timestamp '2026-04-01 00:10:00' where id = ?", recente);

        enviar("GET", "/vendas?empresaId=" + empresa + "&inicio=2026-03-01&fim=2026-03-31", null).andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded.vendas", hasSize(1)))
                .andExpect(jsonPath("$._embedded.vendas[0].identificacao").value("V-ANTIGA"))
                .andExpect(jsonPath("$._embedded.vendas[0].veiculo.tipo").value("SUV"))
                .andExpect(jsonPath("$._links.self.href").value(containsString("inicio=2026-03-01")));
        enviar("GET", "/vendas?empresaId=" + empresa + "&inicio=2026-03-15&fim=2026-03-15", null)
                .andExpect(jsonPath("$._embedded.vendas", hasSize(1)));
        enviar("GET", "/vendas?empresaId=" + empresa + "&inicio=2026-04-01", null)
                .andExpect(jsonPath("$._embedded.vendas[*].identificacao", contains("V-RECENTE")));
        enviar("GET", "/vendas?empresaId=" + empresa + "&fim=2026-03-31", null)
                .andExpect(jsonPath("$._embedded.vendas[*].identificacao", contains("V-ANTIGA")));
        enviar("GET", "/vendas?empresaId=" + empresa, null).andExpect(jsonPath("$._embedded.vendas", hasSize(2)));
        enviar("GET", "/vendas?empresaId=" + empresa + "&inicio=2026-05-01&fim=2026-04-01", null)
                .andExpect(status().isBadRequest());
        enviar("GET", "/vendas?empresaId=" + empresa + "&inicio=01-04-2026", null).andExpect(status().isBadRequest());
    }

    @Test
    void servicoTemDataDeCadastro() throws Exception {
        long servico = criar("/servicos?empresaId=" + empresa, "{\"nome\":\"Alinhamento\",\"valor\":50}");
        enviar("GET", "/servicos/" + servico, null).andExpect(jsonPath("$.cadastro").exists());
        enviar("PUT", "/servicos/" + servico, "{\"nome\":\"Alinhamento\",\"valor\":60}").andExpect(jsonPath("$.cadastro").exists());
    }
}
