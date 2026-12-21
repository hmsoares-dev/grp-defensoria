package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Registro de uma chamada ao PNCP: o que foi enviado, para onde e o que o portal respondeu. */
@Entity
@Table(schema = "licitacoes", name = "envio_pncp")
public class EnvioPncp extends EntidadeAuditavel {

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

    @Column(name = "status_http", updatable = false)
    private Integer statusHttp;

    @Column(columnDefinition = "text", updatable = false)
    private String resposta;

    @Column(nullable = false, updatable = false)
    private boolean sucesso;

    protected EnvioPncp() {
    }

    public EnvioPncp(String operacao, Long pcaId, Long processoId, String ambiente, String metodo, String endereco,
                     String conteudo, Integer statusHttp, String resposta, boolean sucesso) {
        this.operacao = operacao;
        this.pcaId = pcaId;
        this.processoId = processoId;
        this.ambiente = ambiente;
        this.metodo = metodo;
        this.endereco = endereco.length() > 500 ? endereco.substring(0, 500) : endereco;
        this.conteudo = conteudo;
        this.statusHttp = statusHttp;
        this.resposta = resposta;
        this.sucesso = sucesso;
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
}
