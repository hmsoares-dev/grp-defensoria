package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/** Arquivo anexado ao contrato ou à despesa sem contrato. Não é apagado: só desativado, com quem e quando. */
@Entity
@Table(schema = "contratos", name = "anexo")
public class Anexo extends EntidadeAuditavel {

    /** Dono do anexo: contrato, despesa sem contrato ou Ata de Registro de Preço (só um dos três). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contrato_id", updatable = false)
    private Contrato contrato;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "despesa_id", updatable = false)
    private DespesaSemContrato despesa;

    @Column(name = "ata_id", updatable = false)
    private Long ataId;

    @Column(nullable = false, length = 200)
    private String titulo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tipo_anexo_id")
    private ItemApoio tipoAnexo;

    @Column(name = "nome_arquivo", nullable = false, length = 255)
    private String nomeArquivo;

    @Column(name = "tipo_conteudo", nullable = false, length = 100)
    private String tipoConteudo;

    @Column(nullable = false)
    private long tamanho;

    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, updatable = false)
    private byte[] conteudo;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "desativado_em")
    private Instant desativadoEm;

    @Column(name = "desativado_por", length = 100)
    private String desativadoPor;

    protected Anexo() {
    }

    public Anexo(ProcessoFinanceiro origem, String titulo, ItemApoio tipoAnexo, String nomeArquivo, String tipoConteudo,
                 byte[] conteudo) {
        this(titulo, tipoAnexo, nomeArquivo, tipoConteudo, conteudo);
        switch (origem) {
            case Contrato c -> this.contrato = c;
            case DespesaSemContrato ds -> this.despesa = ds;
            default -> throw new IllegalArgumentException("Origem de anexo desconhecida");
        }
    }

    /** Anexo de uma Ata de Registro de Preço. */
    public static Anexo daAta(Long ataId, String titulo, ItemApoio tipoAnexo, String nomeArquivo, String tipoConteudo,
                              byte[] conteudo) {
        Anexo a = new Anexo(titulo, tipoAnexo, nomeArquivo, tipoConteudo, conteudo);
        a.ataId = ataId;
        return a;
    }

    private Anexo(String titulo, ItemApoio tipoAnexo, String nomeArquivo, String tipoConteudo, byte[] conteudo) {
        if (conteudo == null || conteudo.length == 0) {
            throw new RegraNegocioException("O arquivo está vazio.");
        }
        this.titulo = titulo.trim();
        this.tipoAnexo = tipoAnexo.exigirTipo(TipoItemApoio.TIPO_ANEXO);
        this.nomeArquivo = nomeArquivo;
        this.tipoConteudo = tipoConteudo;
        this.conteudo = conteudo;
        this.tamanho = conteudo.length;
    }

    public void alterarTitulo(String novo) {
        if (novo == null || novo.isBlank()) {
            throw new RegraNegocioException("Informe o título do anexo.");
        }
        if (!ativo) {
            throw new RegraNegocioException("Anexo desativado não pode ser alterado.");
        }
        this.titulo = novo.trim();
    }

    public void desativar(String usuario, Instant agora) {
        if (!ativo) {
            throw new RegraNegocioException("Este anexo já está desativado.");
        }
        this.ativo = false;
        this.desativadoPor = usuario;
        this.desativadoEm = agora;
    }

    public Contrato getContrato() { return contrato; }
    public DespesaSemContrato getDespesa() { return despesa; }
    public Long getAtaId() { return ataId; }
    public String getTitulo() { return titulo; }
    public ItemApoio getTipoAnexo() { return tipoAnexo; }
    public String getNomeArquivo() { return nomeArquivo; }
    public String getTipoConteudo() { return tipoConteudo; }
    public long getTamanho() { return tamanho; }
    public byte[] getConteudo() { return conteudo; }
    public boolean isAtivo() { return ativo; }
    public Instant getDesativadoEm() { return desativadoEm; }
    public String getDesativadoPor() { return desativadoPor; }
}
