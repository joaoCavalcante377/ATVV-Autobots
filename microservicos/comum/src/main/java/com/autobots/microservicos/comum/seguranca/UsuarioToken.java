package com.autobots.microservicos.comum.seguranca;

import java.util.Set;

/** Quem fez a requisicao, segundo o token: nome de usuario, ID e perfis no automanager, e o proprio JWT. */
public record UsuarioToken(String nomeUsuario, Long id, Set<String> perfis, String jwt) {
}
