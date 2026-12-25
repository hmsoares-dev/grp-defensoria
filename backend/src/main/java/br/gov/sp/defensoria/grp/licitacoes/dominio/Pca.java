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
 * as demandas das áreas e itens; depois é aprovado e, aprovado, publicado no PNCP. Aprovado ou publicado,
 * fica fechado para inclusões e alterações. Aprovado e ainda não publicado, volta para elaboração por quem
 * aprova o PCA; publicado, só o Administrador ou o perfil Master reabre (tarefa "Reabrir PCA publicado").
 * Depois de reaberto, as mudanças voltam ao PNCP como retificação na próxima publicação.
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

    /** Autoridade competente que aprovou o plano (nome e cargo). */
    @Column(name = "autoridade_aprovacao", length = 200)
    private String autoridadeAprovacao;

    @Column(name = "aprovado_por", length = 100)
    private String aprovadoPor;

    @Column(length = 2000)
    private String observacao;

    @Column(name = "pncp_sequencial")
    private Integer pncpSequencial;

    @Column(name = "pncp_enviado_em")
    private Instant pncpEnviadoEm;

    @Column(name = "motivo_reabertura", length = 1000)
    private String motivoReabertura;

    @Column(name = "reaberto_por", length = 100)
    private String reabertoPor;

    @Column(name = "reaberto_em")
    private Instant reabertoEm;

    protected Pca() {
    }

    public Pca(UnidadeGestora unidadeGestora, int ano) {
        this.unidadeGestora = unidadeGestora;
        this.ano = (short) ano;
    }

    public void alterarObservacao(String observacao) {
        this.observacao = Textos.opcional(observacao, 2000, "A observação");
    }

    /** Inclusões e alterações de itens só com o PCA em elaboração. */
    public void exigirEmElaboracao() {
        if (situacao == SituacaoPca.APROVADO) {
            throw new RegraNegocioException("O PCA " + ano + " está aprovado e fechado para inclusões e alterações. "
                    + "Para mudar, reabra o PCA antes de publicar.");
        }
        if (situacao == SituacaoPca.PUBLICADO) {
            throw new RegraNegocioException("O PCA " + ano + " já foi publicado no PNCP e está fechado para inclusões e "
                    + "alterações. Só o Administrador ou o perfil Master pode reabri-lo.");
        }
    }

    public void aprovar(LocalDate data, String ato, String autoridade, String login, LocalDate hoje) {
        if (situacao != SituacaoPca.ELABORACAO) {
            throw new RegraNegocioException("O PCA " + ano + " já está " + (situacao == SituacaoPca.APROVADO ? "aprovado." : "publicado."));
        }
        this.dataAprovacao = Textos.exigir(data, "A data da aprovação");
        if (dataAprovacao.isAfter(hoje)) {
            throw new RegraNegocioException("A data da aprovação não pode ser futura.");
        }
        this.atoAprovacao = Textos.obrigatorio(ato, 300, "O ato de aprovação (ex.: Ato DPG nº ...)");
        this.autoridadeAprovacao = Textos.obrigatorio(autoridade, 200, "A autoridade competente que aprovou (nome e cargo)");
        this.aprovadoPor = login;
        this.situacao = SituacaoPca.APROVADO;
    }

    /** Aprovado e ainda não publicado: volta para elaboração. */
    public void reabrir() {
        if (situacao == SituacaoPca.ELABORACAO) {
            throw new RegraNegocioException("O PCA " + ano + " já está em elaboração.");
        }
        if (situacao == SituacaoPca.PUBLICADO) {
            throw new RegraNegocioException("O PCA " + ano + " já foi publicado no PNCP: só o Administrador ou o perfil "
                    + "Master pode reabri-lo.");
        }
        voltarParaElaboracao();
    }

    /** Publicado no PNCP: volta para elaboração (Administrador ou Master), com o motivo registrado. */
    public void reabrirPublicado(String motivo, String login) {
        if (situacao != SituacaoPca.PUBLICADO) {
            throw new RegraNegocioException("O PCA " + ano + " não está publicado no PNCP.");
        }
        this.motivoReabertura = Textos.obrigatorio(motivo, 1000, "O motivo da reabertura");
        this.reabertoPor = login;
        this.reabertoEm = Instant.now();
        voltarParaElaboracao();
    }

    private void voltarParaElaboracao() {
        situacao = SituacaoPca.ELABORACAO;
        dataAprovacao = null;
        atoAprovacao = null;
        autoridadeAprovacao = null;
        aprovadoPor = null;
    }

    /** Resposta do PNCP a cada envio: guarda o número do PCA no portal. */
    public void publicadoNoPncp(Integer sequencial) {
        if (sequencial != null) {
            this.pncpSequencial = sequencial;
        }
        this.pncpEnviadoEm = Instant.now();
    }

    /** A publicação não existe mais no PNCP: o plano aprovado pode ser publicado de novo. */
    public void retiradoDoPncp() {
        this.pncpSequencial = null;
        this.pncpEnviadoEm = null;
        if (situacao == SituacaoPca.PUBLICADO) {
            situacao = SituacaoPca.APROVADO;
        }
    }

    /** Tudo enviado ao PNCP: o PCA fica publicado e fechado. */
    public void fecharPublicado() {
        if (situacao != SituacaoPca.APROVADO) {
            throw new RegraNegocioException("Aprove o PCA antes de publicar no PNCP.");
        }
        situacao = SituacaoPca.PUBLICADO;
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

    public String getAutoridadeAprovacao() {
        return autoridadeAprovacao;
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

    public String getMotivoReabertura() {
        return motivoReabertura;
    }

    public String getReabertoPor() {
        return reabertoPor;
    }

    public Instant getReabertoEm() {
        return reabertoEm;
    }
}
