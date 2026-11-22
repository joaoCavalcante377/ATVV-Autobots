package com.autobots.automanager.configuracao;

import java.util.List;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import com.autobots.automanager.adaptadores.UserDetailsServiceImpl;
import com.autobots.automanager.filtros.Autenticador;
import com.autobots.automanager.filtros.Autorizador;
import com.autobots.automanager.filtros.RespostasSeguranca;
import com.autobots.automanager.jwt.ProvedorJwt;
import com.autobots.automanager.servicos.CredencialServico;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Atualizacao de seguranca: autenticacao por JWT, sem sessao no servidor.
 * <ul>
 * <li>POST /login e GET / sao publicos; todas as outras rotas exigem token.</li>
 * <li>O filtro {@link Autenticador} faz o login e emite o token; o {@link Autorizador} le o token em cada requisicao.</li>
 * <li>As permissoes por perfil ficam nos controladores, com @PreAuthorize e o componente "acesso".</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class Seguranca {
    @Bean
    public PasswordEncoder codificadorSenha() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager gerenciadorAutenticacao(UserDetailsServiceImpl servico, PasswordEncoder codificador) {
        DaoAuthenticationProvider provedor = new DaoAuthenticationProvider(servico);
        provedor.setPasswordEncoder(codificador);
        return new ProviderManager(provedor);
    }

    @Bean
    public SecurityFilterChain cadeiaSeguranca(HttpSecurity http, AuthenticationManager gerenciador, ProvedorJwt provedorJwt,
            UserDetailsServiceImpl servico, CredencialServico credenciais, ObjectMapper json) throws Exception {
        RespostasSeguranca respostas = new RespostasSeguranca(json);
        http.cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(sessao -> sessao.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationManager(gerenciador)
                .authorizeHttpRequests(rotas -> rotas
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/").permitAll()
                        .requestMatchers(HttpMethod.POST, "/login").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(erros -> erros
                        .authenticationEntryPoint(respostas.naoAutenticado())
                        .accessDeniedHandler(respostas.acessoNegado()))
                .addFilter(new Autenticador(gerenciador, provedorJwt, credenciais, json))
                .addFilter(new Autorizador(gerenciador, provedorJwt, servico));
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuracao = new CorsConfiguration().applyPermitDefaultValues();
        configuracao.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuracao.setExposedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.LOCATION));
        UrlBasedCorsConfigurationSource fonte = new UrlBasedCorsConfigurationSource();
        fonte.registerCorsConfiguration("/**", configuracao);
        return fonte;
    }
}
