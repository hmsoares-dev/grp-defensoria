package br.gov.sp.defensoria.grp.contratos.aplicacao;

import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal;
import br.gov.sp.defensoria.grp.contratos.dominio.Empenho;
import br.gov.sp.defensoria.grp.contratos.infra.ContratoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.FornecedorRepository;
import br.gov.sp.defensoria.grp.contratos.infra.PagamentoRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class FornecedoresParaPortalService implements FornecedoresParaPortal {

    private final FornecedorRepository fornecedores;
    private final PagamentoRepository pagamentos;
    private final ContratoRepository contratos;

    FornecedoresParaPortalService(FornecedorRepository fornecedores, PagamentoRepository pagamentos,
            ContratoRepository contratos) {
        this.contratos = contratos;
        this.fornecedores = fornecedores;
        this.pagamentos = pagamentos;
    }

    @Override
    public Map<Long, Fornecedor> fornecedores(Collection<Long> ids) {
        return fornecedores.findAllById(ids).stream()
                .map(f -> new Fornecedor(f.getId(), f.getDocumento(), f.getNome(), f.isAtivo()))
                .collect(Collectors.toMap(Fornecedor::id, f -> f));
    }

    @Override
    public List<Contrato> contratos(Long fornecedorId) {
        return contratos.doFornecedor(fornecedorId).stream().map(FornecedoresParaPortalService::contrato).toList();
    }

    @Override
    public List<ContratoComEmpresas> contratosComEmpresas() {
        return contratos.comFornecedores().stream()
                .map(c -> new ContratoComEmpresas(contrato(c), c.getFornecedores().stream().map(f -> f.getNome()).sorted().toList()))
                .toList();
    }

    private static Contrato contrato(br.gov.sp.defensoria.grp.contratos.dominio.Contrato c) {
        return new Contrato(c.getId(), numero(c), c.getUnidadeGestora().getSigla(), c.getObjeto(), c.getSituacao().vigente(),
                c.getDataInicioVigencia(), c.getDataFinalAtual());
    }

    @Override
    public Map<Long, String> numerosDosContratos(Collection<Long> ids) {
        return contratos.findAllById(ids).stream()
                .collect(Collectors.toMap(br.gov.sp.defensoria.grp.contratos.dominio.Contrato::getId, FornecedoresParaPortalService::numero));
    }

    private static String numero(br.gov.sp.defensoria.grp.contratos.dominio.Contrato c) {
        return c.getNumero() + "/" + c.getAno();
    }

    @Override
    public List<Pagamento> pagamentos(Long fornecedorId) {
        return pagamentos.doFornecedor(fornecedorId).stream()
                .map(p -> new Pagamento(p.getId(), origem(p.getProgramacaoDesembolso().getNotaLancamento().getEmpenho()),
                        p.getTipoDocumento(), p.getNumeroDocumento(), p.getDataEmissao(), p.getDataPagamento(),
                        p.getValorPago(), p.valorRetido(), p.valorLiquido()))
                .toList();
    }

    private static String origem(Empenho e) {
        return e.getContrato() != null ? "Contrato " + numero(e.getContrato())
                : "Processo " + e.getDespesa().getProcessoAdministrativo();
    }
}
