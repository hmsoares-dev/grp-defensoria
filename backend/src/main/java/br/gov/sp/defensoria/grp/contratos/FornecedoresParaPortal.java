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

    /** @param numero número/ano, como a pessoa lê no contrato */
    record Contrato(Long id, String numero, String unidadeGestora, String objeto, boolean vigente, LocalDate inicio, LocalDate fim) {
    }

    /** Contratos em que a empresa é fornecedora, também os encerrados, porque a última nota chega depois do fim. */
    List<Contrato> contratos(Long fornecedorId);

    /** @param empresas nomes dos fornecedores do contrato */
    record ContratoComEmpresas(Contrato contrato, List<String> empresas) {
    }

    /** Todos os contratos que têm fornecedor, do mais novo para o mais antigo. */
    List<ContratoComEmpresas> contratosComEmpresas();

    Map<Long, String> numerosDosContratos(Collection<Long> ids);

    Map<Long, Fornecedor> fornecedores(Collection<Long> ids);

    /** Só o que está pago hoje; pagamento todo estornado não aparece. Do mais novo para o mais antigo. */
    List<Pagamento> pagamentos(Long fornecedorId);
}
