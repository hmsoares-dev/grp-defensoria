package br.gov.sp.defensoria.grp.contratos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** O que o módulo de Contratos oferece ao Portal do fornecedor: o cadastro e os pagamentos de cada fornecedor. */
public interface FornecedoresParaPortal {

    record Fornecedor(Long id, String documento, String nome, boolean ativo) {
    }

    /**
     * @param origem contrato (número/ano) ou processo da despesa sem contrato
     * @param valorBruto o que foi pago, já sem o que foi estornado
     */
    record Pagamento(Long id, String origem, String tipoDocumento, String numeroDocumento, LocalDate dataEmissao,
                     LocalDate dataPagamento, BigDecimal valorBruto, BigDecimal valorRetido, BigDecimal valorLiquido) {
    }

    Map<Long, Fornecedor> fornecedores(Collection<Long> ids);

    /** Só o que está pago hoje; pagamento todo estornado não aparece. Do mais novo para o mais antigo. */
    List<Pagamento> pagamentos(Long fornecedorId);
}
