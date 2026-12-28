package br.gov.sp.defensoria.grp.portal.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** O PDF de um envio. À parte dele, para as listas não carregarem o conteúdo. */
@Entity
@Table(schema = "portal", name = "arquivo_envio")
public class ArquivoEnvio extends EntidadeAuditavel {

    @Column(name = "envio_id", nullable = false, updatable = false)
    private Long envioId;

    @Column(name = "nome_arquivo", nullable = false, updatable = false, length = 255)
    private String nomeArquivo;

    @Column(nullable = false, updatable = false)
    private long tamanho;

    @Column(nullable = false, updatable = false)
    private byte[] conteudo;

    protected ArquivoEnvio() {
    }

    public ArquivoEnvio(Long envioId, String nomeArquivo, byte[] conteudo) {
        this.envioId = envioId;
        this.nomeArquivo = nomeArquivo;
        this.conteudo = conteudo;
        this.tamanho = conteudo.length;
    }

    public Long getEnvioId() { return envioId; }
    public String getNomeArquivo() { return nomeArquivo; }
    public byte[] getConteudo() { return conteudo; }
}
