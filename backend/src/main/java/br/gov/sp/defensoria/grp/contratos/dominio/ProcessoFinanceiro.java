package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import java.math.BigDecimal;
import java.util.Set;

/**
 * Origem de uma execução financeira (empenho, notas, programações, pagamentos) e de anexos:
 * um contrato ou uma despesa sem contrato, como o "processo financeiro" do sistema atual.
 */
public interface ProcessoFinanceiro {

    Long getId();

    UnidadeGestora getUnidadeGestora();

    Set<Fornecedor> getFornecedores();

    String getProcessoAdministrativo();

    /** Barra novos empenhos quando o processo está encerrado. */
    void exigirAbertoParaEmpenho();

    /** Teto do total empenhado (valor atualizado do contrato); null quando não há teto. */
    BigDecimal limiteEmpenho();

    /** "o contrato 12/2026" ou "a despesa do processo X", para mensagens. */
    String descricao();
}
