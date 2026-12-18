package br.gov.sp.defensoria.grp.orcamento.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Arquivo guardado com a LOA (PDF da lei publicada, anexos). O conteúdo fica no banco. */
@Entity
@Table(schema = "orcamento", name = "loa_arquivo")
public class ArquivoLoa extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "loa_id", updatable = false)
    private Loa loa;

    @Column(nullable = false, length = 200)
    private String titulo;

    @Column(name = "nome_arquivo", nullable = false, length = 255, updatable = false)
    private String nomeArquivo;

    @Column(name = "tipo_conteudo", nullable = false, length = 100, updatable = false)
    private String tipoConteudo;

    @Column(nullable = false, updatable = false)
    private long tamanho;

    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, updatable = false)
    private byte[] conteudo;

    protected ArquivoLoa() {
    }

    public ArquivoLoa(Loa loa, String titulo, String nomeArquivo, String tipoConteudo, byte[] conteudo) {
        if (titulo == null || titulo.isBlank()) {
            throw new RegraNegocioException("Informe o título do arquivo.");
        }
        if (conteudo == null || conteudo.length == 0) {
            throw new RegraNegocioException("O arquivo está vazio.");
        }
        this.loa = loa;
        this.titulo = titulo.trim();
        this.nomeArquivo = nomeArquivo == null || nomeArquivo.isBlank() ? "arquivo" : nomeArquivo;
        this.tipoConteudo = tipoConteudo == null || tipoConteudo.isBlank() ? "application/octet-stream" : tipoConteudo;
        this.conteudo = conteudo;
        this.tamanho = conteudo.length;
    }

    public Loa getLoa() { return loa; }
    public String getTitulo() { return titulo; }
    public String getNomeArquivo() { return nomeArquivo; }
    public String getTipoConteudo() { return tipoConteudo; }
    public long getTamanho() { return tamanho; }
    public byte[] getConteudo() { return conteudo; }
}
