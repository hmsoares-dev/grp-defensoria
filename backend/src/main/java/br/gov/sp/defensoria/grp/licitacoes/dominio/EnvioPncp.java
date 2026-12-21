package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;

/** Registro de uma chamada ao PNCP: o que foi enviado, para onde e o que o portal respondeu. */
@Entity
@Table(schema = "licitacoes", name = "envio_pncp")
public class EnvioPncp extends EntidadeAuditavel {

    /** Bem acima do tempo de uma chamada, já contando login e novas tentativas. */
    private static final Duration TEMPO_MAXIMO = Duration.ofMinutes(10);

    @Column(nullable = false, length = 120, updatable = false)
    private String operacao;

    @Column(name = "pca_id", updatable = false)
    private Long pcaId;

    @Column(name = "processo_id", updatable = false)
    private Long processoId;

    @Column(nullable = false, length = 15, updatable = false)
    private String ambiente;

    @Column(nullable = false, length = 10, updatable = false)
    private String metodo;

    @Column(nullable = false, length = 500, updatable = false)
    private String endereco;

    @Column(columnDefinition = "text", updatable = false)
    private String conteudo;

    @Column(name = "status_http")
    private Integer statusHttp;

    @Column(columnDefinition = "text")
    private String resposta;

    @Column(nullable = false)
    private boolean sucesso;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private SituacaoEnvio situacao;

    @Column(length = 40, updatable = false)
    private String alvo;

    @Column(name = "versao_alvo", updatable = false)
    private Long versaoAlvo;

    protected EnvioPncp() {
    }

    /** Chamada prestes a sair, gravada antes do envio. */
    public EnvioPncp(String operacao, Long pcaId, Long processoId, String alvo, Long versaoAlvo, String ambiente,
                     String metodo, String endereco, String conteudo) {
        this.operacao = operacao.length() > 120 ? operacao.substring(0, 119) + "…" : operacao;
        this.pcaId = pcaId;
        this.processoId = processoId;
        this.alvo = alvo;
        this.versaoAlvo = versaoAlvo;
        this.ambiente = ambiente;
        this.metodo = metodo;
        this.endereco = endereco.length() > 500 ? endereco.substring(0, 500) : endereco;
        this.conteudo = conteudo;
        this.situacao = SituacaoEnvio.ENVIANDO;
    }

    /** Guarda o que voltou do PNCP (ou o erro de comunicação, sem status). */
    public void responder(SituacaoEnvio situacao, Integer statusHttp, String resposta) {
        this.situacao = situacao;
        this.statusHttp = statusHttp;
        this.resposta = resposta;
        this.sucesso = situacao == SituacaoEnvio.CONCLUIDO;
    }

    /** Primeira publicação do PCA ou da contratação: é ela que recebe o número do PNCP. */
    public boolean primeiraPublicacao() {
        return alvo != null && (alvo.equals("PCA") || alvo.startsWith("COMPRA:"));
    }

    /** Resultado da conferência no portal, feita por uma pessoa. */
    public void conferir(boolean recebido) {
        if (!aConferir()) {
            throw new RegraNegocioException("Este envio não está aguardando conferência.");
        }
        this.situacao = recebido ? SituacaoEnvio.CONCLUIDO : SituacaoEnvio.NAO_RECEBIDO;
        this.sucesso = recebido;
    }

    /**
     * Ninguém sabe se o PNCP recebeu: a conexão caiu, ou o GRP foi desligado no meio do envio (continua
     * ENVIANDO muito depois do tempo máximo de uma chamada).
     */
    public boolean aConferir() {
        return situacao == SituacaoEnvio.INCERTO
                || situacao == SituacaoEnvio.ENVIANDO && getCriadoEm() != null && getCriadoEm().isBefore(Instant.now().minus(TEMPO_MAXIMO));
    }

    public String getOperacao() {
        return operacao;
    }

    public Long getPcaId() {
        return pcaId;
    }

    public Long getProcessoId() {
        return processoId;
    }

    public String getAmbiente() {
        return ambiente;
    }

    public String getMetodo() {
        return metodo;
    }

    public String getEndereco() {
        return endereco;
    }

    public String getConteudo() {
        return conteudo;
    }

    public Integer getStatusHttp() {
        return statusHttp;
    }

    public String getResposta() {
        return resposta;
    }

    public boolean isSucesso() {
        return sucesso;
    }

    public SituacaoEnvio getSituacao() {
        return situacao;
    }

    public String getAlvo() {
        return alvo;
    }

    public Long getVersaoAlvo() {
        return versaoAlvo;
    }
}
