package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoPca;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Plano de Contratações Anual de uma UG para um ano (Lei 14.133/2021, art. 12, VII). Em elaboração recebe
 * as demandas; aprovado, pode ser publicado no PNCP. Depois de aprovado, continua podendo ser revisto
 * (itens incluídos, alterados ou excluídos com justificativa), e as mudanças vão ao PNCP como retificação.
 */
@Entity
@Table(schema = "licitacoes", name = "pca")
public class Pca extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_gestora_id")
    private UnidadeGestora unidadeGestora;

    @Column(nullable = false)
    private short ano;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoPca situacao = SituacaoPca.ELABORACAO;

    @Column(name = "data_aprovacao")
    private LocalDate dataAprovacao;

    @Column(name = "ato_aprovacao", length = 300)
    private String atoAprovacao;

    @Column(name = "aprovado_por", length = 100)
    private String aprovadoPor;

    @Column(length = 2000)
    private String observacao;

    @Column(name = "pncp_sequencial")
    private Integer pncpSequencial;

    @Column(name = "pncp_enviado_em")
    private Instant pncpEnviadoEm;

    protected Pca() {
    }

    public Pca(UnidadeGestora unidadeGestora, int ano) {
        this.unidadeGestora = unidadeGestora;
        this.ano = (short) ano;
    }

    public void alterarObservacao(String observacao) {
        this.observacao = Textos.opcional(observacao, 2000, "A observação");
    }

    public void aprovar(LocalDate data, String ato, String login, LocalDate hoje) {
        if (situacao == SituacaoPca.APROVADO) {
            throw new RegraNegocioException("O PCA " + ano + " já está aprovado.");
        }
        this.dataAprovacao = Textos.exigir(data, "A data da aprovação");
        if (dataAprovacao.isAfter(hoje)) {
            throw new RegraNegocioException("A data da aprovação não pode ser futura.");
        }
        this.atoAprovacao = Textos.obrigatorio(ato, 300, "O ato de aprovação (ex.: Ato DPG nº ...)");
        this.aprovadoPor = login;
        this.situacao = SituacaoPca.APROVADO;
    }

    /** Volta para elaboração (só antes de publicar no PNCP). */
    public void reabrir() {
        if (situacao != SituacaoPca.APROVADO) {
            throw new RegraNegocioException("O PCA " + ano + " ainda está em elaboração.");
        }
        if (pncpSequencial != null) {
            throw new RegraNegocioException("O PCA já foi publicado no PNCP: faça a revisão alterando os itens.");
        }
        situacao = SituacaoPca.ELABORACAO;
        dataAprovacao = null;
        atoAprovacao = null;
        aprovadoPor = null;
    }

    public void publicadoNoPncp(Integer sequencial) {
        if (sequencial != null) {
            this.pncpSequencial = sequencial;
        }
        this.pncpEnviadoEm = Instant.now();
    }

    public boolean publicado() {
        return pncpSequencial != null;
    }

    public UnidadeGestora getUnidadeGestora() {
        return unidadeGestora;
    }

    public int getAno() {
        return ano;
    }

    public SituacaoPca getSituacao() {
        return situacao;
    }

    public LocalDate getDataAprovacao() {
        return dataAprovacao;
    }

    public String getAtoAprovacao() {
        return atoAprovacao;
    }

    public String getAprovadoPor() {
        return aprovadoPor;
    }

    public String getObservacao() {
        return observacao;
    }

    public Integer getPncpSequencial() {
        return pncpSequencial;
    }

    public Instant getPncpEnviadoEm() {
        return pncpEnviadoEm;
    }
}
