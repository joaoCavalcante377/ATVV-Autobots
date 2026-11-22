package com.autobots.automanager.representacoes;

import java.util.Date;
import java.util.Set;
import com.autobots.automanager.enumeracoes.PerfilUsuario;

/** Resposta do login: o token deve ser enviado nas proximas requisicoes no cabecalho "Authorization: Bearer <token>". */
public record LoginResposta(String tipo, String token, Date expiracao, long usuarioId, String nome, Set<PerfilUsuario> perfis) {
}
