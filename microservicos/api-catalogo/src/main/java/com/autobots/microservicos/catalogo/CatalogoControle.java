package com.autobots.microservicos.catalogo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.autobots.microservicos.comum.modelos.Automanager;
import com.autobots.microservicos.comum.modelos.DescricaoServico;
import com.autobots.microservicos.comum.modelos.EmpresaResumo;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Mercadorias e servicos disponiveis para venda em cada empresa (loja). Uma mercadoria esta disponivel quando tem
 * estoque (quantidade maior que zero) e nao passou da validade. Com ?todas=true a lista inclui as indisponiveis.
 */
@RestController
public class CatalogoControle {
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final Automanager automanager;

    public CatalogoControle(Automanager automanager) {
        this.automanager = automanager;
    }

    /** Mercadoria como o automanager a devolve; o fornecedor so aparece como link. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record MercadoriaAutomanager(Long id, String nome, String descricao, BigDecimal valor, long quantidade,
            OffsetDateTime cadastro, LocalDate fabricacao, LocalDate validade, @JsonProperty("_links") Links links) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Links(Link fornecedor) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Link(String href) {
    }

    public record Mercadoria(Long id, String nome, String descricao, BigDecimal valor, long quantidade, OffsetDateTime cadastro,
            LocalDate fabricacao, LocalDate validade, Long fornecedorId, boolean disponivel) {
    }

    public record Servico(Long id, String nome, String descricao, BigDecimal valor, OffsetDateTime cadastro) {
    }

    public record CatalogoEmpresa(EmpresaResumo empresa, LocalDate data, int totalMercadorias, int totalServicos,
            List<Mercadoria> mercadorias, List<Servico> servicos) {
    }

    @GetMapping("/")
    public DescricaoServico raiz() {
        return DescricaoServico.de("api-catalogo",
                "Mercadorias e servicos disponiveis para venda por empresa (loja), com data de cadastro, nome, descricao e valor",
                "GET /empresas/{empresaId}/catalogo", "GET /empresas/{empresaId}/catalogo?todas=true");
    }

    @GetMapping("/empresas/{empresaId}/catalogo")
    public CatalogoEmpresa catalogo(@PathVariable long empresaId, @RequestParam(defaultValue = "false") boolean todas) {
        EmpresaResumo empresa = automanager.empresa(empresaId);
        LocalDate hoje = LocalDate.now(FUSO);
        List<Mercadoria> mercadorias = automanager.cliente()
                .listar(MercadoriaAutomanager.class, "mercadorias", "/mercadorias?empresaId={id}", empresaId).stream()
                .map(m -> converter(m, hoje))
                .filter(m -> todas || m.disponivel())
                .sorted(Comparator.comparing(Mercadoria::nome, String.CASE_INSENSITIVE_ORDER).thenComparing(Mercadoria::id))
                .toList();
        List<Servico> servicos = automanager.cliente()
                .listar(Servico.class, "servicos", "/servicos?empresaId={id}", empresaId).stream()
                .sorted(Comparator.comparing(Servico::nome, String.CASE_INSENSITIVE_ORDER).thenComparing(Servico::id))
                .toList();
        return new CatalogoEmpresa(empresa, hoje, mercadorias.size(), servicos.size(), mercadorias, servicos);
    }

    private static Mercadoria converter(MercadoriaAutomanager m, LocalDate hoje) {
        boolean disponivel = m.quantidade() > 0 && (m.validade() == null || !m.validade().isBefore(hoje));
        return new Mercadoria(m.id(), m.nome(), m.descricao(), m.valor(), m.quantidade(), m.cadastro(), m.fabricacao(),
                m.validade(), fornecedorId(m.links()), disponivel);
    }

    /** O automanager informa o fornecedor como link .../usuarios/{id}; o ID e o ultimo trecho. */
    static Long fornecedorId(Links links) {
        if (links == null || links.fornecedor() == null || links.fornecedor().href() == null) return null;
        String href = links.fornecedor().href();
        try {
            return Long.valueOf(href.substring(href.lastIndexOf('/') + 1));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
