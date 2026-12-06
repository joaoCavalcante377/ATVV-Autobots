package com.autobots.automanager.configuracao;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Usa o fuso de spring.jackson.time-zone (America/Sao_Paulo) como fuso padrao da JVM. Assim as datas gravadas no banco,
 * as datas mostradas no JSON e os limites de periodo das vendas ("de 01/03 a 31/03") seguem o mesmo relogio, mesmo
 * quando o servidor ou o container esta em UTC. Roda antes de criar qualquer componente (inclusive o banco H2, que
 * guarda o fuso na primeira consulta); registrado em META-INF/spring.factories.
 */
public class FusoHorario implements EnvironmentPostProcessor {
    @Override
    public void postProcessEnvironment(ConfigurableEnvironment ambiente, SpringApplication aplicacao) {
        TimeZone.setDefault(TimeZone.getTimeZone(ambiente.getProperty("spring.jackson.time-zone", "America/Sao_Paulo")));
    }
}
