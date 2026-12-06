package com.autobots.microservicos.veiculos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import com.autobots.microservicos.comum.http.ClienteServico;
import com.autobots.microservicos.comum.http.ClientesHttp;
import com.autobots.microservicos.comum.modelos.DescricaoServico;
import com.autobots.microservicos.comum.modelos.EmpresaResumo;
import com.autobots.microservicos.comum.modelos.Pessoa;

/**
 * Veiculos atendidos por uma empresa (loja): os veiculos que aparecem nas vendas dela. Este servico nao consulta o
 * automanager: compoe a resposta com outros dois micro-servicos, repassando o token de quem fez a requisicao.
 * <ul>
 * <li>api-vendas: as vendas da empresa, com o veiculo atendido em cada uma;</li>
 * <li>api-clientes: o cadastro completo dos clientes, para mostrar o contato do proprietario.</li>
 * </ul>
 */
@RestController
public class VeiculoControle {
    private final ClienteServico vendas;
    private final ClienteServico clientes;

    public VeiculoControle(ClientesHttp http, @Value("${microservicos.vendas.url}") String vendasUrl,
            @Value("${microservicos.clientes.url}") String clientesUrl) {
        this.vendas = http.para("api-vendas", vendasUrl);
        this.clientes = http.para("api-clientes", clientesUrl);
    }

    // ---------- respostas dos outros micro-servicos (so os campos usados aqui) ----------

    record PessoaVenda(Long id, String nome) {
    }

    record VeiculoVenda(Long id, String placa, String modelo, String tipo) {
    }

    record Venda(Long id, String identificacao, OffsetDateTime cadastro, PessoaVenda cliente, VeiculoVenda veiculo,
            BigDecimal valorTotal) {
    }

    record VendasEmpresa(EmpresaResumo empresa, List<Venda> vendas) {
    }

    record ClientesEmpresa(List<Pessoa> clientes) {
    }

    // ---------- resposta deste servico ----------

    public record Periodo(LocalDate inicio, LocalDate fim) {
    }

    public record Atendimento(Long vendaId, String identificacao, OffsetDateTime data, BigDecimal valor) {
    }

    public record VeiculoAtendido(Long id, String placa, String modelo, String tipo, Pessoa proprietario, int quantidadeAtendimentos,
            OffsetDateTime primeiroAtendimento, OffsetDateTime ultimoAtendimento, BigDecimal valorTotal,
            List<Atendimento> atendimentos) {
    }

    public record VeiculosEmpresa(EmpresaResumo empresa, Periodo periodo, int total, List<VeiculoAtendido> veiculos) {
    }

    @GetMapping("/")
    public DescricaoServico raiz() {
        return DescricaoServico.de("api-veiculos",
                "Veiculos atendidos por empresa (loja), com o proprietario e os atendimentos; compoe api-vendas e api-clientes",
                "GET /empresas/{empresaId}/veiculos", "GET /empresas/{empresaId}/veiculos?inicio=2026-01-01&fim=2026-12-31");
    }

    @GetMapping("/empresas/{empresaId}/veiculos")
    public VeiculosEmpresa listar(@PathVariable long empresaId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim) {
        if (inicio != null && fim != null && inicio.isAfter(fim)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O inicio do periodo precisa ser anterior ou igual ao fim");
        }
        StringBuilder caminho = new StringBuilder("/empresas/{id}/vendas");
        List<Object> variaveis = new ArrayList<>(List.of(empresaId));
        String separador = "?";
        if (inicio != null) {
            caminho.append(separador).append("inicio={inicio}");
            variaveis.add(inicio);
            separador = "&";
        }
        if (fim != null) {
            caminho.append(separador).append("fim={fim}");
            variaveis.add(fim);
        }
        VendasEmpresa vendasEmpresa = vendas.obter(VendasEmpresa.class, caminho.toString(), variaveis.toArray());
        List<Venda> comVeiculo = vendasEmpresa.vendas() == null ? List.of()
                : vendasEmpresa.vendas().stream().filter(v -> v.veiculo() != null && v.veiculo().id() != null).toList();

        Map<Long, Pessoa> cadastros = Map.of();
        if (!comVeiculo.isEmpty()) {
            ClientesEmpresa resposta = clientes.obter(ClientesEmpresa.class, "/empresas/{id}/clientes", empresaId);
            if (resposta.clientes() != null) {
                cadastros = resposta.clientes().stream().collect(Collectors.toMap(Pessoa::id, Function.identity(), (a, b) -> a));
            }
        }

        Map<Long, List<Venda>> porVeiculo = new LinkedHashMap<>();
        comVeiculo.forEach(v -> porVeiculo.computeIfAbsent(v.veiculo().id(), id -> new ArrayList<>()).add(v));
        List<VeiculoAtendido> veiculos = new ArrayList<>();
        for (List<Venda> doVeiculo : porVeiculo.values()) veiculos.add(montar(doVeiculo, cadastros));
        veiculos.sort(Comparator.comparing(VeiculoAtendido::ultimoAtendimento, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(VeiculoAtendido::id));
        return new VeiculosEmpresa(vendasEmpresa.empresa(), new Periodo(inicio, fim), veiculos.size(), veiculos);
    }

    private static VeiculoAtendido montar(List<Venda> doVeiculo, Map<Long, Pessoa> cadastros) {
        List<Venda> ordenadas = doVeiculo.stream()
                .sorted(Comparator.comparing(Venda::cadastro, Comparator.nullsFirst(Comparator.naturalOrder()))).toList();
        Venda ultima = ordenadas.get(ordenadas.size() - 1);
        VeiculoVenda veiculo = ultima.veiculo();
        // O proprietario e o cliente da venda; com o cadastro da api-clientes ganha documentos, telefones e e-mails.
        PessoaVenda cliente = ultima.cliente();
        Pessoa proprietario = cliente == null ? null
                : cadastros.getOrDefault(cliente.id(), new Pessoa(cliente.id(), cliente.nome(), null, null, null, null, null, null));
        List<Atendimento> atendimentos = ordenadas.stream()
                .map(v -> new Atendimento(v.id(), v.identificacao(), v.cadastro(), v.valorTotal())).toList();
        BigDecimal total = ordenadas.stream().map(Venda::valorTotal).filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new VeiculoAtendido(veiculo.id(), veiculo.placa(), veiculo.modelo(), veiculo.tipo(), proprietario,
                atendimentos.size(), ordenadas.get(0).cadastro(), ultima.cadastro(), total, atendimentos);
    }
}
