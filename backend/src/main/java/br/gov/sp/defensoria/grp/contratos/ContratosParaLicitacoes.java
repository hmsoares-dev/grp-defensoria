package br.gov.sp.defensoria.grp.contratos;

import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Pessoa;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * O que o módulo de Contratos oferece ao módulo de Planejamento e Licitações: os fornecedores (vencedores dos
 * itens) e os contratos e atas de registro de preço que nasceram de cada processo de contratação, ligados pelo
 * número do processo administrativo.
 */
public interface ContratosParaLicitacoes {

    /** Contrato ou ARP do processo. tipo: CONTRATO ou ATA. valor: atual do contrato ou total registrado na ata. */
    record Instrumento(String tipo, Long id, String numeroAno, String situacao, String objeto, BigDecimal valor,
                       LocalDate dataFinal, List<String> fornecedores) {
    }

    /** Fornecedores pelo id (os que não existem ficam de fora). */
    Map<Long, Pessoa> fornecedores(Collection<Long> ids);

    /** Contratos e atas com o mesmo processo administrativo. */
    List<Instrumento> instrumentosDoProcesso(String processoAdministrativo);
}
