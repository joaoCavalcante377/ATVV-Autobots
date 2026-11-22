package com.autobots.automanager.autorizacao;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongPredicate;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import com.autobots.automanager.adaptadores.UserDetailsImpl;
import com.autobots.automanager.entidades.*;
import com.autobots.automanager.enumeracoes.PerfilUsuario;
import com.autobots.automanager.repositorios.*;

/**
 * Regras de autorizacao por perfil (Tabela 1 do enunciado), usadas nos controladores com
 * {@code @PreAuthorize("@acesso....")} e para filtrar as listagens.
 * <ul>
 * <li>ADMINISTRADOR: tudo, inclusive usuarios administradores.</li>
 * <li>GERENTE: usuarios gerentes, vendedores, clientes (e fornecedores); mercadorias, servicos e vendas.</li>
 * <li>VENDEDOR: usuarios clientes; leitura de mercadorias e servicos; cria vendas em seu nome e le as suas.</li>
 * <li>CLIENTE: le o proprio cadastro e as vendas em que foi o consumidor.</li>
 * </ul>
 * Gerenciar um usuario significa poder cadastrar, ler, alterar e excluir o usuario e seus dados (telefones, endereco,
 * documentos, e-mails, credenciais e veiculos). So e possivel gerenciar quem tem apenas perfis gerenciaveis por quem
 * faz a requisicao, e so e possivel atribuir esses perfis. Assim ninguem promove um usuario acima do proprio nivel.
 */
@Component("acesso")
@Transactional(readOnly = true)
public class Acesso {
    private static final Set<PerfilUsuario> EQUIPE = EnumSet.of(PerfilUsuario.ADMINISTRADOR, PerfilUsuario.GERENTE, PerfilUsuario.VENDEDOR);

    private final UsuarioRepositorio usuarios;
    private final EmpresaRepositorio empresas;
    private final VeiculoRepositorio veiculos;
    private final VendaRepositorio vendas;
    private final TelefoneRepositorio telefones;
    private final EnderecoRepositorio enderecos;
    private final DocumentoRepositorio documentos;
    private final EmailRepositorio emails;
    private final CredencialRepositorio credenciais;

    public Acesso(UsuarioRepositorio usuarios, EmpresaRepositorio empresas, VeiculoRepositorio veiculos, VendaRepositorio vendas,
            TelefoneRepositorio telefones, EnderecoRepositorio enderecos, DocumentoRepositorio documentos, EmailRepositorio emails,
            CredencialRepositorio credenciais) {
        this.usuarios = usuarios;
        this.empresas = empresas;
        this.veiculos = veiculos;
        this.vendas = vendas;
        this.telefones = telefones;
        this.enderecos = enderecos;
        this.documentos = documentos;
        this.emails = emails;
        this.credenciais = credenciais;
    }

    /** Usuario autenticado na requisicao atual, se houver. */
    public Optional<UserDetailsImpl> atual() {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacao == null || autenticacao instanceof AnonymousAuthenticationToken) return Optional.empty();
        return autenticacao.getPrincipal() instanceof UserDetailsImpl usuario ? Optional.of(usuario) : Optional.empty();
    }

    private Set<PerfilUsuario> perfis() {
        return atual().map(UserDetailsImpl::getPerfis).orElse(Set.of());
    }

    public boolean tem(PerfilUsuario perfil) {
        return perfis().contains(perfil);
    }

    /** Administrador, gerente ou vendedor. */
    public boolean equipe() {
        return perfis().stream().anyMatch(EQUIPE::contains);
    }

    /** Administrador ou gerente: CRUD de mercadorias, servicos e vendas. */
    public boolean gestao() {
        return tem(PerfilUsuario.ADMINISTRADOR) || tem(PerfilUsuario.GERENTE);
    }

    public boolean eu(Long usuarioId) {
        return usuarioId != null && atual().map(u -> u.getUsuarioId() == usuarioId).orElse(false);
    }

    /** Perfis que o usuario atual pode atribuir e gerenciar. */
    public Set<PerfilUsuario> gerenciaveis() {
        Set<PerfilUsuario> resultado = EnumSet.noneOf(PerfilUsuario.class);
        Set<PerfilUsuario> meus = perfis();
        if (meus.contains(PerfilUsuario.ADMINISTRADOR)) resultado.addAll(EnumSet.allOf(PerfilUsuario.class));
        if (meus.contains(PerfilUsuario.GERENTE)) {
            resultado.addAll(EnumSet.of(PerfilUsuario.GERENTE, PerfilUsuario.VENDEDOR, PerfilUsuario.CLIENTE, PerfilUsuario.FORNECEDOR));
        }
        if (meus.contains(PerfilUsuario.VENDEDOR)) resultado.add(PerfilUsuario.CLIENTE);
        return resultado;
    }

    /** Todos os perfis informados podem ser atribuidos pelo usuario atual. */
    public boolean podeAtribuir(Collection<PerfilUsuario> perfis) {
        return perfis != null && !perfis.isEmpty() && gerenciaveis().containsAll(perfis);
    }

    // ---------- usuarios ----------

    public boolean podeGerenciar(Usuario usuario) {
        return podeAtribuir(usuario.getPerfis());
    }

    public boolean podeVer(Usuario usuario) {
        return eu(usuario.getId()) || podeGerenciar(usuario);
    }

    /** Usuario inexistente e liberado para que a API responda 404. */
    public boolean podeGerenciarUsuario(Long id) {
        if (id == null) return true;
        return usuarios.findById(id).map(this::podeGerenciar).orElse(true);
    }

    public boolean podeVerUsuario(Long id) {
        if (id == null) return true;
        return eu(id) || podeGerenciarUsuario(id);
    }

    // ---------- dados que pertencem a um usuario ou a uma empresa ----------

    /** Dados de empresa (telefones, endereco) sao lidos pela equipe. Filtro ausente e liberado e a lista e filtrada. */
    public boolean podeVerDono(Long usuarioId, Long empresaId) {
        return (usuarioId == null || podeVerUsuario(usuarioId)) && (empresaId == null || equipe());
    }

    /** Dados de empresa so sao alterados pelo administrador. */
    public boolean podeGerenciarDono(Long usuarioId, Long empresaId) {
        if (usuarioId == null && empresaId == null) return tem(PerfilUsuario.ADMINISTRADOR);
        return (usuarioId == null || podeGerenciarUsuario(usuarioId)) && (empresaId == null || tem(PerfilUsuario.ADMINISTRADOR));
    }

    public boolean podeVerTelefone(long id) {
        return podeVerDono(usuarios.idPorTelefone(id), empresas.idPorTelefone(id), id, telefones::existsById);
    }

    public boolean podeGerenciarTelefone(long id) {
        return podeGerenciarDono(usuarios.idPorTelefone(id), empresas.idPorTelefone(id), id, telefones::existsById);
    }

    public boolean podeVerEndereco(long id) {
        return podeVerDono(usuarios.idPorEndereco(id), empresas.idPorEndereco(id), id, enderecos::existsById);
    }

    public boolean podeGerenciarEndereco(long id) {
        return podeGerenciarDono(usuarios.idPorEndereco(id), empresas.idPorEndereco(id), id, enderecos::existsById);
    }

    public boolean podeVerDocumento(long id) {
        return podeVerDono(usuarios.idPorDocumento(id), Optional.empty(), id, documentos::existsById);
    }

    public boolean podeGerenciarDocumento(long id) {
        return podeGerenciarDono(usuarios.idPorDocumento(id), Optional.empty(), id, documentos::existsById);
    }

    public boolean podeVerEmail(long id) {
        return podeVerDono(usuarios.idPorEmail(id), Optional.empty(), id, emails::existsById);
    }

    public boolean podeGerenciarEmail(long id) {
        return podeGerenciarDono(usuarios.idPorEmail(id), Optional.empty(), id, emails::existsById);
    }

    public boolean podeVerCredencial(long id) {
        return podeVerDono(usuarios.donoDaCredencial(id).map(Usuario::getId), Optional.empty(), id, credenciais::existsById);
    }

    public boolean podeGerenciarCredencial(long id) {
        return podeGerenciarDono(usuarios.donoDaCredencial(id).map(Usuario::getId), Optional.empty(), id, credenciais::existsById);
    }

    /** Registro inexistente e liberado (resposta 404); registro sem dono so e acessivel ao administrador. */
    private boolean podeVerDono(Optional<Long> usuarioId, Optional<Long> empresaId, long id, LongPredicate existe) {
        if (usuarioId.isPresent()) return podeVerUsuario(usuarioId.get());
        if (empresaId.isPresent()) return equipe();
        return !existe.test(id) || tem(PerfilUsuario.ADMINISTRADOR);
    }

    private boolean podeGerenciarDono(Optional<Long> usuarioId, Optional<Long> empresaId, long id, LongPredicate existe) {
        if (usuarioId.isPresent()) return podeGerenciarUsuario(usuarioId.get());
        if (empresaId.isPresent()) return tem(PerfilUsuario.ADMINISTRADOR);
        return !existe.test(id) || tem(PerfilUsuario.ADMINISTRADOR);
    }

    // ---------- veiculos (pertencem a um cliente) ----------

    public boolean podeVer(Veiculo veiculo) {
        return podeVer(veiculo.getProprietario());
    }

    public boolean podeVerVeiculo(long id) {
        return veiculos.findById(id).map(this::podeVer).orElse(true);
    }

    public boolean podeGerenciarVeiculo(long id) {
        return veiculos.findById(id).map(v -> podeGerenciar(v.getProprietario())).orElse(true);
    }

    // ---------- vendas ----------

    /** Gestao le todas; o vendedor, as que registrou; o cliente, as compras dele. */
    public boolean podeVer(Venda venda) {
        return gestao()
                || (tem(PerfilUsuario.VENDEDOR) && eu(venda.getFuncionario().getId()))
                || (tem(PerfilUsuario.CLIENTE) && eu(venda.getCliente().getId()));
    }

    public boolean podeVerVenda(long id) {
        return vendas.findById(id).map(this::podeVer).orElse(true);
    }

    /** Gestao registra qualquer venda; o vendedor, somente vendas feitas por ele mesmo. */
    public boolean podeRegistrarVenda(Long funcionarioId) {
        return gestao() || (tem(PerfilUsuario.VENDEDOR) && eu(funcionarioId));
    }
}
