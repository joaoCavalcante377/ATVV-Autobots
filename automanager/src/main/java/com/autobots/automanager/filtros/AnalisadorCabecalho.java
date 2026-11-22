package com.autobots.automanager.filtros;

/** Extrai o token do cabecalho "Authorization: Bearer <token>". */
class AnalisadorCabecalho {
    private final String cabecalho;

    AnalisadorCabecalho(String cabecalho) {
        this.cabecalho = cabecalho;
    }

    String obterJwt() {
        return cabecalho.substring("Bearer ".length()).strip();
    }
}
