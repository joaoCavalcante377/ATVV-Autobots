package com.autobots.microservicos.funcionarios;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import com.autobots.microservicos.comum.modelos.Automanager;
import com.autobots.microservicos.comum.modelos.DescricaoServico;
import com.autobots.microservicos.comum.modelos.EmpresaResumo;
import com.autobots.microservicos.comum.modelos.Pessoa;

/**
 * Funcionarios de cada empresa (loja): os usuarios associados a ela com perfil GERENTE ou VENDEDOR, com perfis,
 * documentos, telefones, e-mails e endereco.
 */
@RestController
public class FuncionarioControle {
    static final List<String> PERFIS_FUNCIONARIO = List.of("GERENTE", "VENDEDOR");

    private final Automanager automanager;

    public FuncionarioControle(Automanager automanager) {
        this.automanager = automanager;
    }

    public record FuncionariosEmpresa(EmpresaResumo empresa, int total, List<Pessoa> funcionarios) {
    }

    @GetMapping("/")
    public DescricaoServico raiz() {
        return DescricaoServico.de("api-funcionarios",
                "Funcionarios (gerentes e vendedores) cadastrados por empresa (loja), com as informacoes completas",
                "GET /empresas/{empresaId}/funcionarios", "GET /empresas/{empresaId}/funcionarios?perfil=GERENTE|VENDEDOR");
    }

    @GetMapping("/empresas/{empresaId}/funcionarios")
    public FuncionariosEmpresa listar(@PathVariable long empresaId, @RequestParam(required = false) String perfil) {
        List<String> perfis = PERFIS_FUNCIONARIO;
        if (perfil != null) {
            String pedido = perfil.strip().toUpperCase();
            if (!PERFIS_FUNCIONARIO.contains(pedido)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "perfil deve ser GERENTE ou VENDEDOR");
            }
            perfis = List.of(pedido);
        }
        EmpresaResumo empresa = automanager.empresa(empresaId);
        // Um usuario pode ser gerente e vendedor ao mesmo tempo: o mapa evita repeti-lo.
        Map<Long, Pessoa> funcionarios = new LinkedHashMap<>();
        for (String p : perfis) {
            automanager.cliente().listar(Pessoa.class, "usuarios", "/usuarios?empresaId={id}&perfil={perfil}", empresaId, p)
                    .forEach(f -> funcionarios.putIfAbsent(f.id(), f));
        }
        List<Pessoa> ordenados = funcionarios.values().stream()
                .sorted(Comparator.comparing(Pessoa::nome, String.CASE_INSENSITIVE_ORDER).thenComparing(Pessoa::id)).toList();
        return new FuncionariosEmpresa(empresa, ordenados.size(), ordenados);
    }
}
