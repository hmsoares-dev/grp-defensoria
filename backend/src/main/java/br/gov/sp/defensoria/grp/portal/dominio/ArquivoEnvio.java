package br.gov.sp.defensoria.grp.portal.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** PDF de um envio: a nota fiscal ou uma certidão. */
@Entity
@Table(schema = "portal", name = "arquivo_envio")
public class ArquivoEnvio extends EntidadeAuditavel {

    @Column(name = "envio_id", nullable = false, updatable = false)
    private Long envioId;

    /** Tipo da certidão; nulo no arquivo da nota. */
    @Column(name = "certidao_codigo", updatable = false, length = 30)
    private String certidaoCodigo;

    @Column(name = "certidao_nome", updatable = false, length = 300)
    private String certidaoNome;

    @Column(name = "nome_arquivo", nullable = false, updatable = false, length = 255)
    private String nomeArquivo;

    @Column(nullable = false, updatable = false)
    private long tamanho;

    @Column(nullable = false, updatable = false)
    private byte[] conteudo;

    protected ArquivoEnvio() {
    }

    public ArquivoEnvio(Long envioId, String certidaoCodigo, String certidaoNome, String nomeArquivo, byte[] conteudo) {
        this.envioId = envioId;
        this.certidaoCodigo = certidaoCodigo;
        this.certidaoNome = certidaoNome;
        this.nomeArquivo = nomeArquivo;
        this.conteudo = conteudo;
        this.tamanho = conteudo.length;
    }

    public Long getEnvioId() { return envioId; }
    public String getNomeArquivo() { return nomeArquivo; }
    public byte[] getConteudo() { return conteudo; }
}
