package com.autobots.microservicos.vendas;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import com.autobots.microservicos.comum.modelos.Automanager;
import com.autobots.microservicos.comum.modelos.DescricaoServico;
import com.autobots.microservicos.comum.modelos.EmpresaResumo;

/**
 * Servicos e pecas (mercadorias) vendidos por uma empresa (loja) em um periodo. Traz cada venda e o resumo dos itens
 * vendidos: quantas vezes cada item foi vendido e quanto rendeu.
 */
@RestController
public class VendaControle {
    private final Automanager automanager;

    public VendaControle(Automanager automanager) {
        this.automanager = automanager;
    }

    public record Pessoa(Long id, String nome) {
    }

    public record Veiculo(Long id, String placa, String modelo, String tipo) {
    }

    public record Item(Long id, String nome, BigDecimal valor) {
    }

    public record Venda(Long id, String identificacao, OffsetDateTime cadastro, Pessoa cliente, Pessoa funcionario,
            Veiculo veiculo, List<Item> mercadorias, List<Item> servicos, BigDecimal valorTotal) {
        public Venda {
            mercadorias = mercadorias == null ? List.of() : mercadorias;
            servicos = servicos == null ? List.of() : servicos;
            valorTotal = valorTotal == null ? BigDecimal.ZERO : valorTotal;
        }
    }

    public record Periodo(LocalDate inicio, LocalDate fim) {
    }

    public record ItemVendido(Long id, String nome, int quantidade, BigDecimal valorTotal) {
    }

    public record ItensVendidos(List<ItemVendido> mercadorias, List<ItemVendido> servicos) {
    }

    public record VendasEmpresa(EmpresaResumo empresa, Periodo periodo, int quantidadeVendas, BigDecimal valorTotal,
            ItensVendidos itensVendidos, List<Venda> vendas) {
    }

    @GetMapping("/")
    public DescricaoServico raiz() {
        return DescricaoServico.de("api-vendas",
                "Servicos e pecas vendidos por empresa (loja) em um periodo; inicio e fim sao datas inclusivas (AAAA-MM-DD)",
                "GET /empresas/{empresaId}/vendas?inicio=2026-01-01&fim=2026-12-31");
    }

    @GetMapping("/empresas/{empresaId}/vendas")
    public VendasEmpresa listar(@PathVariable long empresaId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim) {
        if (inicio != null && fim != null && inicio.isAfter(fim)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O inicio do periodo precisa ser anterior ou igual ao fim");
        }
        EmpresaResumo empresa = automanager.empresa(empresaId);
        StringBuilder caminho = new StringBuilder("/vendas?empresaId={id}");
        List<Object> variaveis = new ArrayList<>(List.of(empresaId));
        if (inicio != null) {
            caminho.append("&inicio={inicio}");
            variaveis.add(inicio);
        }
        if (fim != null) {
            caminho.append("&fim={fim}");
            variaveis.add(fim);
        }
        List<Venda> vendas = automanager.cliente().listar(Venda.class, "vendas", caminho.toString(), variaveis.toArray()).stream()
                .sorted(Comparator.comparing(Venda::cadastro).thenComparing(Venda::id)).toList();
        BigDecimal total = vendas.stream().map(Venda::valorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        var itens = new ItensVendidos(resumir(vendas.stream().flatMap(v -> v.mercadorias().stream()).toList()),
                resumir(vendas.stream().flatMap(v -> v.servicos().stream()).toList()));
        return new VendasEmpresa(empresa, new Periodo(inicio, fim), vendas.size(), total, itens, vendas);
    }

    /** Agrupa os itens pelo ID: quantidade de vendas em que aparecem e soma dos valores. */
    static List<ItemVendido> resumir(List<Item> itens) {
        Map<Long, ItemVendido> porId = new LinkedHashMap<>();
        for (Item item : itens) {
            porId.merge(item.id(), new ItemVendido(item.id(), item.nome(), 1, item.valor()),
                    (a, b) -> new ItemVendido(a.id(), a.nome(), a.quantidade() + 1, a.valorTotal().add(b.valorTotal())));
        }
        return porId.values().stream()
                .sorted(Comparator.comparing(ItemVendido::quantidade).reversed().thenComparing(ItemVendido::id)).toList();
    }
}
