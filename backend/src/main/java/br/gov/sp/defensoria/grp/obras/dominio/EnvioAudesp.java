package br.gov.sp.defensoria.grp.obras.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Registro de um arquivo enviado ao Audesp: o conteúdo enviado, a data e o protocolo do TCE-SP. */
@Entity
@Table(schema = "obras", name = "envio_audesp")
public class EnvioAudesp extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "obra_id")
    private Obra obra;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DocumentoAudesp documento;

    @Column(nullable = false, length = 30)
    private String referencia;

    @Column(nullable = false)
    private boolean retificacao;

    @Column(nullable = false, columnDefinition = "text")
    private String conteudo;

    @Column(length = 60)
    private String protocolo;

    @Column(name = "data_envio", nullable = false)
    private LocalDate dataEnvio;

    protected EnvioAudesp() {
    }

    public EnvioAudesp(Obra obra, DocumentoAudesp documento, String referencia, boolean retificacao, String conteudo,
                       String protocolo, LocalDate dataEnvio) {
        this.obra = obra;
        this.documento = documento;
        this.referencia = referencia == null ? "" : referencia;
        this.retificacao = retificacao;
        this.conteudo = conteudo;
        this.protocolo = protocolo == null || protocolo.isBlank() ? null : protocolo.trim();
        this.dataEnvio = dataEnvio;
    }

    public Obra getObra() {
        return obra;
    }

    public DocumentoAudesp getDocumento() {
        return documento;
    }

    public String getReferencia() {
        return referencia;
    }

    public boolean isRetificacao() {
        return retificacao;
    }

    public String getConteudo() {
        return conteudo;
    }

    public String getProtocolo() {
        return protocolo;
    }

    public LocalDate getDataEnvio() {
        return dataEnvio;
    }
}
