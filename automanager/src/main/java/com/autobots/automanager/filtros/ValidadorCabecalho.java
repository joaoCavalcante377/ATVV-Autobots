package com.autobots.automanager.filtros;

/** Confere se o cabecalho Authorization traz um token no formato "Bearer <token>". */
class ValidadorCabecalho {
    private final String cabecalho;

    ValidadorCabecalho(String cabecalho) {
        this.cabecalho = cabecalho;
    }

    boolean validar() {
        return cabecalho != null && cabecalho.startsWith("Bearer ") && !cabecalho.substring(7).isBlank();
    }
}
