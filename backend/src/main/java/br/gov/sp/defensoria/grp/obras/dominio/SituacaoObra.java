package br.gov.sp.defensoria.grp.obras.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/**
 * Situação da obra a partir de uma data (em execução, atrasada, paralisada com o motivo, encerrada).
 * Códigos do domínio "Situação da Obra" do Audesp; a última situação até o fim do semestre vai na
 * atualização semestral.
 */
@Entity
@Table(schema = "obras", name = "situacao")
public class SituacaoObra extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "obra_id")
    private Obra obra;

    @Column(nullable = false)
    private short codigo;

    /** Nome da situação na lista quando foi informada: uma mudança na lista não altera o histórico. */
    @Column(nullable = false, updatable = false, length = 300)
    private String descricao;

    @Column(name = "data_situacao", nullable = false)
    private LocalDate dataSituacao;

    @Column(name = "data_paralisacao")
    private LocalDate dataParalisacao;

    @Column(length = 2000)
    private String motivo;

    protected SituacaoObra() {
    }

    public SituacaoObra(Obra obra, int codigo, String descricao, LocalDate dataSituacao, LocalDate dataParalisacao, String motivo) {
        if (dataSituacao == null) {
            throw new RegraNegocioException("Informe a data da situação.");
        }
        if (dataSituacao.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("A data da situação não pode ser futura.");
        }
        boolean paralisada = DominiosAudesp.paralisada(codigo);
        if (paralisada && dataParalisacao == null) {
            throw new RegraNegocioException("Informe a data em que a obra foi paralisada.");
        }
        if (paralisada && dataParalisacao.isAfter(dataSituacao)) {
            throw new RegraNegocioException("A data da paralisação não pode ser depois da data da situação.");
        }
        String m = motivo == null || motivo.isBlank() ? null : motivo.trim();
        if (codigo == 49 && m == null) {
            throw new RegraNegocioException("Na situação \"Paralisada - outros motivos\", descreva o motivo.");
        }
        this.obra = obra;
        this.codigo = (short) codigo;
        this.descricao = descricao;
        this.dataSituacao = dataSituacao;
        this.dataParalisacao = paralisada ? dataParalisacao : null;
        this.motivo = m;
    }

    public Obra getObra() {
        return obra;
    }

    public int getCodigo() {
        return codigo;
    }

    public String getDescricao() {
        return descricao;
    }

    public LocalDate getDataSituacao() {
        return dataSituacao;
    }

    public LocalDate getDataParalisacao() {
        return dataParalisacao;
    }

    public String getMotivo() {
        return motivo;
    }
}
