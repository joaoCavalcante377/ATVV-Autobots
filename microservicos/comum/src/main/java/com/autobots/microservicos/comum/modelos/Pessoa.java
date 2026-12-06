package com.autobots.microservicos.comum.modelos;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/** Cadastro completo de um usuario do automanager: perfis, documentos, telefones, e-mails e endereco. */
public record Pessoa(Long id, String nome, String nomeSocial, Set<String> perfis, List<Documento> documentos,
        List<Telefone> telefones, List<Email> emails, Endereco endereco) {

    public record Documento(Long id, String tipo, String numero, LocalDate dataEmissao) {
    }

    public record Telefone(Long id, String ddd, String numero) {
    }

    public record Email(Long id, String endereco) {
    }

    public record Endereco(Long id, String estado, String cidade, String bairro, String rua, String numero,
            String codigoPostal, String informacoesAdicionais) {
    }
}
