package com.autobots.microservicos.comum.seguranca;

import java.io.IOException;
import java.util.List;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Seguranca de todos os micro-servicos: sem sessao, token JWT emitido pelo automanager (POST /login) e acesso
 * restrito aos perfis de microservico.perfis-permitidos (por padrao ADMINISTRADOR e GERENTE).
 * Apenas GET / (descricao do servico) e publico.
 */
@Configuration
@EnableWebSecurity
public class SegurancaMicroservico {
    @Bean
    public SecurityFilterChain cadeiaSeguranca(HttpSecurity http, ObjectMapper json,
            @Value("${automanager.jwt.segredo:}") String segredo,
            @Value("${microservico.perfis-permitidos:ADMINISTRADOR,GERENTE}") List<String> perfisPermitidos) throws Exception {
        String[] perfis = perfisPermitidos.stream().map(String::strip).filter(p -> !p.isEmpty()).toArray(String[]::new);
        http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(sessao -> sessao.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(rotas -> rotas
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/").permitAll()
                        .anyRequest().hasAnyRole(perfis))
                .exceptionHandling(erros -> erros
                        .authenticationEntryPoint((req, resp, e) -> {
                            resp.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                            escrever(json, req, resp, HttpStatus.UNAUTHORIZED,
                                    "Envie o token JWT obtido em POST /login do automanager no cabecalho Authorization: Bearer <token>");
                        })
                        .accessDeniedHandler((req, resp, e) -> escrever(json, req, resp, HttpStatus.FORBIDDEN,
                                "Este micro-servico e restrito aos perfis " + String.join(", ", perfis))))
                .addFilterBefore(new FiltroJwt(ChaveJwt.de(segredo)), BasicAuthenticationFilter.class);
        return http.build();
    }

    private static void escrever(ObjectMapper json, HttpServletRequest req, HttpServletResponse resp, HttpStatus status,
            String detalhe) throws IOException {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setInstance(java.net.URI.create(req.getRequestURI()));
        resp.setStatus(status.value());
        resp.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        resp.setCharacterEncoding("UTF-8");
        json.writeValue(resp.getOutputStream(), problema);
    }
}
