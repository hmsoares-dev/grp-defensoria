package br.gov.sp.defensoria.grp.orcamento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * O que o Orçamento precisa saber da execução da despesa (empenhos, liquidações e pagamentos), que fica nos
 * módulos de Contratos, ARP e Despesa sem contrato. O módulo de Contratos implementa; assim o Orçamento não
 * depende dele (Contratos já depende do Orçamento para escolher a dotação).
 */
public interface ExecucaoDaDespesa {

    record Totais(BigDecimal empenhado, BigDecimal liquidado, BigDecimal pago) {
        public static final Totais ZERO = new Totais(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    /** Origem do empenho: contrato, contrato assinado a partir de ARP, ou despesa sem contrato. */
    enum Origem { CONTRATO, ATA, DESPESA }

    record EmpenhoDaDotacao(Long id, String numero, LocalDate dataEmissao, Origem origem, Long origemId,
                            String descricaoOrigem, String fornecedor, BigDecimal valor, BigDecimal liquidado,
                            BigDecimal pago) {
    }

    /** Totais de cada dotação (as que não têm empenho não aparecem). */
    Map<Long, Totais> totaisPorDotacao(Collection<Long> dotacaoIds);

    List<EmpenhoDaDotacao> empenhosDaDotacao(Long dotacaoId);
}
