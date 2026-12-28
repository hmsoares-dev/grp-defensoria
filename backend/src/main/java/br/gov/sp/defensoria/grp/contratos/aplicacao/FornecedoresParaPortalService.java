package br.gov.sp.defensoria.grp.contratos.aplicacao;

import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal;
import br.gov.sp.defensoria.grp.contratos.dominio.Empenho;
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

    FornecedoresParaPortalService(FornecedorRepository fornecedores, PagamentoRepository pagamentos) {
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
    public List<Pagamento> pagamentos(Long fornecedorId) {
        return pagamentos.doFornecedor(fornecedorId).stream()
                .map(p -> new Pagamento(p.getId(), origem(p.getProgramacaoDesembolso().getNotaLancamento().getEmpenho()),
                        p.getTipoDocumento(), p.getNumeroDocumento(), p.getDataEmissao(), p.getDataPagamento(),
                        p.getValorPago(), p.valorRetido(), p.valorLiquido()))
                .toList();
    }

    private static String origem(Empenho e) {
        return e.getContrato() != null ? "Contrato " + e.getContrato().getNumero() + "/" + e.getContrato().getAno()
                : "Processo " + e.getDespesa().getProcessoAdministrativo();
    }
}
