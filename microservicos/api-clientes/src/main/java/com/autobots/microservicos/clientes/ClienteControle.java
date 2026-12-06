package com.autobots.microservicos.clientes;

import java.util.Comparator;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import com.autobots.microservicos.comum.modelos.Automanager;
import com.autobots.microservicos.comum.modelos.DescricaoServico;
import com.autobots.microservicos.comum.modelos.EmpresaResumo;
import com.autobots.microservicos.comum.modelos.Pessoa;

/** Clientes cadastrados em cada empresa (loja), com documentos, telefones, e-mails e endereco. */
@RestController
public class ClienteControle {
    private final Automanager automanager;

    public ClienteControle(Automanager automanager) {
        this.automanager = automanager;
    }

    public record ClientesEmpresa(EmpresaResumo empresa, int total, List<Pessoa> clientes) {
    }

    @GetMapping("/")
    public DescricaoServico raiz() {
        return DescricaoServico.de("api-clientes", "Clientes cadastrados por empresa (loja), com as informacoes completas",
                "GET /empresas/{empresaId}/clientes");
    }

    @GetMapping("/empresas/{empresaId}/clientes")
    public ClientesEmpresa listar(@PathVariable long empresaId) {
        EmpresaResumo empresa = automanager.empresa(empresaId);
        List<Pessoa> clientes = automanager.cliente()
                .listar(Pessoa.class, "usuarios", "/usuarios?empresaId={id}&perfil=CLIENTE", empresaId).stream()
                .sorted(Comparator.comparing(Pessoa::nome, String.CASE_INSENSITIVE_ORDER).thenComparing(Pessoa::id))
                .toList();
        return new ClientesEmpresa(empresa, clientes.size(), clientes);
    }
}
