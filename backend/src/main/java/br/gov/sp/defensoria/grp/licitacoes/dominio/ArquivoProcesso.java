package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Table;
import java.time.Instant;

/** Arquivo do processo (edital, aviso, ETP e TR assinados, minuta...) que pode ser publicado no PNCP. */
@Entity
@Table(schema = "licitacoes", name = "arquivo")
public class ArquivoProcesso extends EntidadeAuditavel {

    public static final long TAMANHO_MAXIMO = 30L * 1024 * 1024;

    @Column(name = "processo_id", nullable = false, updatable = false)
    private Long processoId;

    @Column(name = "tipo_documento", nullable = false)
    private int tipoDocumento;

    @Column(nullable = false, length = 255)
    private String titulo;

    @Column(name = "nome_arquivo", nullable = false, length = 255)
    private String nomeArquivo;

    @Column(name = "tipo_conteudo", nullable = false, length = 100)
    private String tipoConteudo;

    @Column(nullable = false)
    private long tamanho;

    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false)
    private byte[] conteudo;

    @Column(name = "pncp_sequencial")
    private Integer pncpSequencial;

    @Column(name = "pncp_enviado_em")
    private Instant pncpEnviadoEm;

    protected ArquivoProcesso() {
    }

    public ArquivoProcesso(Long processoId, Integer tipoDocumento, String titulo, String nomeArquivo,
                           String tipoConteudo, byte[] conteudo) {
        this.processoId = processoId;
        this.tipoDocumento = Textos.exigir(tipoDocumento, "O tipo do documento");
        this.titulo = Textos.obrigatorio(titulo, 255, "O título do documento");
        this.nomeArquivo = Textos.obrigatorio(nomeArquivo, 255, "O arquivo");
        this.tipoConteudo = tipoConteudo == null || tipoConteudo.isBlank() ? "application/octet-stream" : tipoConteudo;
        if (conteudo == null || conteudo.length == 0) {
            throw new RegraNegocioException("O arquivo está vazio.");
        }
        if (conteudo.length > TAMANHO_MAXIMO) {
            throw new RegraNegocioException("O arquivo tem mais de 30 MB.");
        }
        this.conteudo = conteudo;
        this.tamanho = conteudo.length;
    }

    public void enviadoAoPncp(Integer sequencial) {
        this.pncpSequencial = sequencial;
        this.pncpEnviadoEm = Instant.now();
    }

    public void retiradoDoPncp() {
        this.pncpSequencial = null;
        this.pncpEnviadoEm = null;
    }

    public boolean enviado() {
        return pncpEnviadoEm != null;
    }

    public Long getProcessoId() {
        return processoId;
    }

    public int getTipoDocumento() {
        return tipoDocumento;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getNomeArquivo() {
        return nomeArquivo;
    }

    public String getTipoConteudo() {
        return tipoConteudo;
    }

    public long getTamanho() {
        return tamanho;
    }

    public byte[] getConteudo() {
        return conteudo;
    }

    public Integer getPncpSequencial() {
        return pncpSequencial;
    }

    public Instant getPncpEnviadoEm() {
        return pncpEnviadoEm;
    }
}
