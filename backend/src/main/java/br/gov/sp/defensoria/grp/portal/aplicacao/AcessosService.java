package br.gov.sp.defensoria.grp.portal.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal.Fornecedor;
import br.gov.sp.defensoria.grp.portal.dominio.AcessoFornecedor;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A Defensoria dá, renova e retira o acesso de cada pessoa ao portal. */
@Service
@Transactional
public class AcessosService {

    private final AcessoFornecedorRepository acessos;
    private final FornecedoresParaPortal fornecedores;
    private final Credenciais credenciais;

    AcessosService(AcessoFornecedorRepository acessos, FornecedoresParaPortal fornecedores, Credenciais credenciais) {
        this.acessos = acessos;
        this.fornecedores = fornecedores;
        this.credenciais = credenciais;
    }

    public enum Situacao {
        CONVIDADO, CONVITE_VENCIDO, COM_SENHA, SEM_ACESSO
    }

    public record AcessoDto(Long id, Long fornecedorId, String fornecedor, String documento, String nome, String email,
                            Situacao situacao, Instant conviteExpiraEm, Instant ultimoAcessoEm) {
    }

    /** O código do convite só aparece aqui, uma vez: o banco guarda apenas o resumo dele. */
    public record AcessoConvidado(AcessoDto acesso, String convite) {
    }

    @Transactional(readOnly = true)
    public List<AcessoDto> listar() {
        List<AcessoFornecedor> lista = acessos.findAll();
        Map<Long, Fornecedor> empresas = fornecedores.fornecedores(lista.stream().map(AcessoFornecedor::getFornecedorId).distinct().toList());
        Map<Long, Credenciais.Estado> estados = credenciais.estados();
        return lista.stream().map(a -> dto(a, empresas.get(a.getFornecedorId()), estados.get(a.getId())))
                .sorted(java.util.Comparator.comparing(AcessoDto::fornecedor, String.CASE_INSENSITIVE_ORDER).thenComparing(AcessoDto::nome))
                .toList();
    }

    public AcessoConvidado incluir(Long fornecedorId, String nome, String email) {
        Fornecedor f = fornecedores.fornecedores(List.of(fornecedorId)).get(fornecedorId);
        if (f == null || !f.ativo()) {
            throw new RegraNegocioException("Escolha um fornecedor ativo no cadastro.");
        }
        if (acessos.findByEmail(AcessoFornecedor.normalizar(email)).isPresent()) {
            throw new RegraNegocioException("Este e-mail já tem acesso ao portal. Cada pessoa usa um e-mail próprio.");
        }
        return convidar(acessos.saveAndFlush(new AcessoFornecedor(fornecedorId, nome, email)));
    }

    /** Também serve para quem esqueceu a senha: a antiga deixa de valer. */
    public AcessoConvidado convidar(Long id) {
        AcessoFornecedor a = acesso(id);
        if (!a.isAtivo()) {
            throw new RegraNegocioException("Este acesso foi retirado. Devolva o acesso antes de gerar o convite.");
        }
        return convidar(a);
    }

    private AcessoConvidado convidar(AcessoFornecedor a) {
        a.convidar(Instant.now());
        String codigo = credenciais.convidar(a.getId());
        return new AcessoConvidado(dto(a), codigo);
    }

    public AcessoDto definirAtivo(Long id, boolean ativo) {
        AcessoFornecedor a = acesso(id);
        a.definirAtivo(ativo);
        if (!ativo) {
            credenciais.encerrarSessoes(id);
        }
        return dto(a);
    }

    private AcessoFornecedor acesso(Long id) {
        return acessos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Acesso não encontrado."));
    }

    private AcessoDto dto(AcessoFornecedor a) {
        return dto(a, fornecedores.fornecedores(List.of(a.getFornecedorId())).get(a.getFornecedorId()), credenciais.estados().get(a.getId()));
    }

    private static AcessoDto dto(AcessoFornecedor a, Fornecedor f, Credenciais.Estado e) {
        Instant expira = e == null ? null : e.conviteExpiraEm();
        Situacao s = !a.isAtivo() || !f.ativo() ? Situacao.SEM_ACESSO
                : e != null && e.comSenha() ? Situacao.COM_SENHA
                : expira != null && expira.isAfter(Instant.now()) ? Situacao.CONVIDADO : Situacao.CONVITE_VENCIDO;
        return new AcessoDto(a.getId(), f.id(), f.nome(), f.documento(), a.getNome(), a.getEmail(), s, expira,
                e == null ? null : e.ultimoAcessoEm());
    }
}
