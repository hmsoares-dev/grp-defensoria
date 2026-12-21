package br.gov.sp.defensoria.grp.contratos;

import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * O que o módulo de Contratos oferece ao módulo de Imóveis: os contratos de cada Unidade (locação e demais),
 * os aditivos e reajustes e o que foi pago, para compor o custo do imóvel. Os dados do contrato são os mesmos
 * que vão para Obras ({@link ContratosParaObras.Contrato}).
 */
public interface ContratosParaImoveis {

    /** Aditivo ou reajuste do contrato. especie: ADITIVO ou REAJUSTE; valor com sinal (negativo é supressão). */
    record Alteracao(Long id, String especie, String nome, String tipo, String indice, BigDecimal percentual,
                     BigDecimal valor, LocalDate dataAssinatura, LocalDate dataInicioVigencia, LocalDate dataFinal) {
    }

    /** Reajuste previsto no contrato: se tem cláusula de reajuste e a data-base (início ou último reajuste). */
    record Reajuste(Long contratoId, boolean comReajuste, String indice, LocalDate dataBase) {
    }

    /** Total pago no mês (pela data do pagamento) num contrato. */
    record PagamentoMes(Long contratoId, int ano, int mes, BigDecimal valor) {
    }

    List<Contrato> contratos(Collection<Long> ids);

    /** Contratos para escolher (por número, processo, objeto ou fornecedor). */
    List<Contrato> pesquisar(String texto);

    /** Aditivos e reajustes do contrato, na ordem em que foram assinados. */
    List<Alteracao> alteracoes(Long contratoId);

    List<Reajuste> reajustes(Collection<Long> contratoIds);

    List<PagamentoMes> pagamentos(Collection<Long> contratoIds);
}
