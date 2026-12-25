package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import br.gov.sp.defensoria.grp.contratos.dominio.TipoDocumentoPagamento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** O que a execução financeira precisa saber dos atestes: qual fatura foi atestada e quanto pode ser pago. */
@Component
public class AtestesParaPagamento {

    public record AtesteParaPagar(Long id, Long contratoId, Long despesaId, boolean atestado, LocalDate competencia,
                                  TipoDocumentoPagamento tipoDocumento, String numeroDocumento, LocalDate dataEmissao,
                                  LocalDate dataAteste, BigDecimal valorDocumento, BigDecimal valorAtestado,
                                  BigDecimal valorAPagar) {
    }

    private final AtesteRepository atestes;

    AtestesParaPagamento(AtesteRepository atestes) {
        this.atestes = atestes;
    }

    @Transactional(readOnly = true)
    public List<AtesteParaPagar> doContrato(Long contratoId) {
        return atestes.findAllByContratoIdOrderByCompetenciaDescIdDesc(contratoId).stream()
                .map(AtestesParaPagamento::de).toList();
    }

    @Transactional(readOnly = true)
    public List<AtesteParaPagar> daDespesa(Long despesaId) {
        return atestes.findAllByDespesaIdOrderByCompetenciaDescIdDesc(despesaId).stream()
                .map(AtestesParaPagamento::de).toList();
    }

    @Transactional(readOnly = true)
    public Optional<AtesteParaPagar> porId(Long id) {
        return atestes.findById(id).map(AtestesParaPagamento::de);
    }

    private static AtesteParaPagar de(Ateste a) {
        return new AtesteParaPagar(a.getId(), a.getContrato() == null ? null : a.getContrato().getId(),
                a.getDespesa() == null ? null : a.getDespesa().getId(), a.getSituacao() == Ateste.Situacao.ATESTADO,
                a.getCompetencia(), a.getTipoDocumento(), a.getNumeroDocumento(), a.getDataEmissao(), a.getDataAteste(),
                a.getValorDocumento(), a.getValorAtestado(), a.getValorAPagar());
    }
}
