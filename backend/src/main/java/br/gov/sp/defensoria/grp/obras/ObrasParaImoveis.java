package br.gov.sp.defensoria.grp.obras;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/** O que o módulo de Obras oferece ao módulo de Imóveis: as obras feitas em cada Unidade e o contrato de cada uma. */
public interface ObrasParaImoveis {

    /** Obra com a situação mais recente (código e descrição do Audesp) e a data do recebimento definitivo. */
    record Obra(Long id, String nome, Long contratoId, Integer situacaoCodigo, String situacaoDescricao,
                LocalDate dataInicio, LocalDate recebimentoDefinitivo) {
    }

    List<Obra> obras(Collection<Long> ids);

    /** Obras para escolher (por nome, número do contrato ou objeto). */
    List<Obra> pesquisar(String texto);
}
