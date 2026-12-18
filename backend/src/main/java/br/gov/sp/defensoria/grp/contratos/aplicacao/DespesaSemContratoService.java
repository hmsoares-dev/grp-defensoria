package br.gov.sp.defensoria.grp.contratos.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.contratos.dominio.Anexo;
import br.gov.sp.defensoria.grp.contratos.dominio.DespesaSemContrato;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.ItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.SituacaoDespesa;
import br.gov.sp.defensoria.grp.contratos.infra.AnexoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.DespesaFiltros;
import br.gov.sp.defensoria.grp.contratos.infra.DespesaSemContratoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.EmpenhoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.FornecedorRepository;
import br.gov.sp.defensoria.grp.contratos.infra.ItemApoioRepository;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Módulo Despesa sem contrato: cadastro (estrutura, fornecedores, objeto, processos, status,
 * classificação e centros de custo) e anexos. A execução financeira fica no ExecucaoService.
 */
@Service
@Transactional
public class DespesaSemContratoService {

    private final DespesaSemContratoRepository despesas;
    private final FornecedorRepository fornecedores;
    private final ItemApoioRepository apoio;
    private final UnidadeGestoraRepository unidades;
    private final EmpenhoRepository empenhos;
    private final AnexoRepository anexos;
    private final ContratosService contratos;

    public DespesaSemContratoService(DespesaSemContratoRepository despesas, FornecedorRepository fornecedores,
                                     ItemApoioRepository apoio, UnidadeGestoraRepository unidades,
                                     EmpenhoRepository empenhos, AnexoRepository anexos, ContratosService contratos) {
        this.despesas = despesas;
        this.fornecedores = fornecedores;
        this.apoio = apoio;
        this.unidades = unidades;
        this.empenhos = empenhos;
        this.anexos = anexos;
        this.contratos = contratos;
    }

    /** Resultado da pesquisa com o total empenhado de cada despesa (o "valor total" do sistema atual). */
    public record Pesquisa(List<DespesaSemContrato> despesas, Map<Long, BigDecimal> empenhado) {
    }

    @Transactional(readOnly = true)
    public Pesquisa pesquisar(DespesaFiltros filtros) {
        List<DespesaSemContrato> lista = despesas.findAll(filtros.especificacao(),
                Sort.by(Sort.Order.desc("criadoEm"), Sort.Order.desc("id")));
        Map<Long, BigDecimal> empenhado = new HashMap<>();
        if (!lista.isEmpty()) {
            for (Object[] linha : empenhos.empenhadoPorDespesa(lista.stream().map(DespesaSemContrato::getId).toList())) {
                empenhado.put((Long) linha[0], (BigDecimal) linha[1]);
            }
        }
        return new Pesquisa(lista, empenhado);
    }

    @Transactional(readOnly = true)
    public DespesaSemContrato despesa(Long id) {
        return despesas.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Despesa sem contrato não encontrada."));
    }

    @Transactional(readOnly = true)
    public BigDecimal empenhado(Long id) {
        return empenhos.findAllByDespesaIdOrderByAnoAscNumeroAsc(id).stream()
                .map(e -> e.getValor()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public record DadosDespesa(Long unidadeGestoraId, String processoAdministrativo, String processoPagamento,
                               SituacaoDespesa situacao, String objeto, String justificativa, Long classificacaoId,
                               List<Long> fornecedorIds, List<Long> centroCustoIds) {
    }

    public DespesaSemContrato incluir(DadosDespesa d) {
        DespesaSemContrato.Dados dados = resolver(d);
        exigirUgLiberada(dados.unidadeGestora());
        dados.fornecedores().forEach(f -> {
            if (!f.isAtivo()) {
                throw new RegraNegocioException("O fornecedor " + f.getNome() + " está inativo.");
            }
        });
        return despesas.save(new DespesaSemContrato(dados));
    }

    public DespesaSemContrato alterar(Long id, DadosDespesa d) {
        DespesaSemContrato despesa = despesa(id);
        DespesaSemContrato.Dados dados = resolver(d);
        if (!despesa.getUnidadeGestora().getId().equals(d.unidadeGestoraId())) {
            if (!empenhos.findAllByDespesaIdOrderByAnoAscNumeroAsc(id).isEmpty()) {
                throw new RegraNegocioException("Despesa com empenho não pode mudar de Unidade Gestora.");
            }
            exigirUgLiberada(dados.unidadeGestora());
        }
        var usados = empenhos.findAllByDespesaIdOrderByAnoAscNumeroAsc(id).stream().map(e -> e.getFornecedor()).toList();
        for (Fornecedor f : usados) {
            if (!dados.fornecedores().contains(f)) {
                throw new RegraNegocioException("O fornecedor " + f.getNome() + " tem empenho nesta despesa e não pode sair da lista.");
            }
        }
        despesa.alterar(dados);
        return despesa;
    }

    /** Despesa sem contrato usa as UGs liberadas para Contratos no módulo Tabelas. */
    private static void exigirUgLiberada(UnidadeGestora ug) {
        if (!ug.disponivelEm(UnidadeGestora.UsoModulo.CONTRATOS)) {
            throw new RegraNegocioException("A Unidade Gestora " + ug.getCodigo() + " não está liberada para Contratos e despesas.");
        }
    }

    private DespesaSemContrato.Dados resolver(DadosDespesa d) {
        UnidadeGestora ug = unidades.findById(d.unidadeGestoraId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade Gestora não encontrada."));
        List<Fornecedor> fs = d.fornecedorIds() == null ? List.of() : fornecedores.findAllById(d.fornecedorIds());
        if (d.fornecedorIds() != null && fs.size() != d.fornecedorIds().stream().distinct().count()) {
            throw new RecursoNaoEncontradoException("Fornecedor não encontrado.");
        }
        List<ItemApoio> centros = d.centroCustoIds() == null ? List.of() : apoio.findAllById(d.centroCustoIds());
        if (d.centroCustoIds() != null && centros.size() != d.centroCustoIds().stream().distinct().count()) {
            throw new RecursoNaoEncontradoException("Centro de custo não encontrado.");
        }
        ItemApoio classificacao = d.classificacaoId() == null ? null : apoio.findById(d.classificacaoId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Classificação não encontrada."));
        return new DespesaSemContrato.Dados(ug, d.processoAdministrativo(), d.processoPagamento(), d.situacao(),
                d.objeto(), d.justificativa(), classificacao, fs, centros);
    }

    // ---------- Anexos (baixar e desativar ficam nas rotas /anexos/{id} dos contratos) ----------

    @Transactional(readOnly = true)
    public List<Anexo> anexos(Long despesaId) {
        despesa(despesaId);
        return anexos.findAllByDespesaIdOrderByCriadoEmDesc(despesaId);
    }

    public Anexo incluirAnexo(Long despesaId, String titulo, Long tipoAnexoId, String nomeArquivo, String tipoConteudo,
                              byte[] conteudo) {
        return contratos.incluirAnexo(despesa(despesaId), titulo, tipoAnexoId, nomeArquivo, tipoConteudo, conteudo);
    }
}
