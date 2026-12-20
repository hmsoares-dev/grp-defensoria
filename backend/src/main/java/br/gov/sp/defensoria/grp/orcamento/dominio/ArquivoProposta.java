package br.gov.sp.defensoria.grp.orcamento.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Table;

/** Arquivo guardado com a POS ou a PLOA de um exercício (PDF, planilha). O conteúdo fica no banco. */
@Entity
@Table(schema = "orcamento", name = "proposta_arquivo")
public class ArquivoProposta extends EntidadeAuditavel {

    @Column(nullable = false, updatable = false)
    private short exercicio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 4, updatable = false)
    private EtapaProposta etapa;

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

    protected ArquivoProposta() {
    }

    public ArquivoProposta(int exercicio, EtapaProposta etapa, String titulo, String nomeArquivo, String tipoConteudo,
                           byte[] conteudo) {
        if (exercicio < 2000 || exercicio > 2100) {
            throw new RegraNegocioException("Exercício inválido.");
        }
        if (titulo == null || titulo.isBlank()) {
            throw new RegraNegocioException("Informe o título do arquivo.");
        }
        if (conteudo == null || conteudo.length == 0) {
            throw new RegraNegocioException("O arquivo está vazio.");
        }
        this.exercicio = (short) exercicio;
        this.etapa = etapa;
        this.titulo = titulo.trim();
        this.nomeArquivo = nomeArquivo == null || nomeArquivo.isBlank() ? "arquivo" : nomeArquivo;
        this.tipoConteudo = tipoConteudo == null || tipoConteudo.isBlank() ? "application/octet-stream" : tipoConteudo;
        this.conteudo = conteudo;
        this.tamanho = conteudo.length;
    }

    public int getExercicio() { return exercicio; }
    public EtapaProposta getEtapa() { return etapa; }
    public String getTitulo() { return titulo; }
    public String getNomeArquivo() { return nomeArquivo; }
    public String getTipoConteudo() { return tipoConteudo; }
    public long getTamanho() { return tamanho; }
    public byte[] getConteudo() { return conteudo; }
}
