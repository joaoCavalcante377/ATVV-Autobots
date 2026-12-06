package com.autobots.microservicos.clientes;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

/** Le os componentes do proprio servico e os do modulo comum (seguranca JWT, cliente HTTP e erros). */
@SpringBootApplication(scanBasePackages = "com.autobots.microservicos", exclude = UserDetailsServiceAutoConfiguration.class)
public class ApiClientesApplication {
    public static void main(String[] args) {
        SpringApplication.run(ApiClientesApplication.class, args);
    }
}
