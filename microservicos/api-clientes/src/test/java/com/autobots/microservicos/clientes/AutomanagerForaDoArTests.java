package com.autobots.microservicos.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import com.autobots.microservicos.comum.seguranca.ChaveJwt;
import com.autobots.microservicos.comum.teste.ServidorFalso;
import com.autobots.microservicos.comum.teste.TokensTeste;

/** Automanager fora do ar resulta em 503, e o servico nao inicia sem o segredo compartilhado. */
@SpringBootTest(properties = "automanager.jwt.segredo=" + TokensTeste.SEGREDO)
@AutoConfigureMockMvc
class AutomanagerForaDoArTests {
    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registro) {
        // Abre e fecha um servidor para obter uma porta livre, onde ninguem estara escutando.
        String url;
        try (ServidorFalso desligado = new ServidorFalso()) {
            url = desligado.url();
        }
        registro.add("automanager.url", () -> url);
    }

    @Test
    void automanagerForaDoArResulta503() throws Exception {
        mvc.perform(get("/empresas/1/clientes").header("Authorization", TokensTeste.token("admin", 1, "ADMINISTRADOR")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("O servico automanager nao respondeu"));
    }

    @Test
    void segredoAusenteOuCurtoImpedeAInicializacao() {
        assertThat(assertThrows(IllegalStateException.class, () -> ChaveJwt.de("")).getMessage()).contains("AUTOMANAGER_JWT_SEGREDO");
        assertThrows(IllegalStateException.class, () -> ChaveJwt.de("curto"));
    }
}
