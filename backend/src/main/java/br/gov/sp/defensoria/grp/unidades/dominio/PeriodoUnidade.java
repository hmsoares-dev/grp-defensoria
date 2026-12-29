package br.gov.sp.defensoria.grp.unidades.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Os dados da Unidade em uma época. Sem fim, vale daqui em diante. */
@Entity
@Table(schema = "unidades", name = "periodo_unidade")
public class PeriodoUnidade extends EntidadeAuditavel {

    /** @param regionalId não se usa quando há Unidade superior: a Regional é a dela */
    public record Dados(String nome, String sigla, String tipo, Long regionalId, Long superiorId, Endereco endereco,
                        String observacao) {

        public Dados normalizados(boolean regional) {
            boolean dentroDeOutra = superiorId != null;
            return new Dados(Textos.obrigatorio(nome, 300, "O nome"), Textos.opcional(sigla, 20, "A sigla"),
                    regional ? null : Textos.obrigatorio(tipo, 30, "O tipo"),
                    regional || dentroDeOutra ? null : regionalId, regional ? null : superiorId,
                    (endereco == null ? new Endereco(null, null, null, null, null, null, null) : endereco).normalizado(),
                    Textos.opcional(observacao, 2000, "A observação"));
        }
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_id", updatable = false)
    private UnidadeDefensoria unidade;

    @Column(nullable = false, updatable = false)
    private LocalDate inicio;

    private LocalDate fim;

    @Column(nullable = false, updatable = false, length = 500)
    private String motivo;

    @Column(name = "motivo_fim", length = 500)
    private String motivoFim;

    @Column(nullable = false, length = 300)
    private String nome;

    @Column(length = 20)
    private String sigla;

    @Column(length = 30)
    private String tipo;

    @Column(name = "regional_id")
    private Long regionalId;

    @Column(name = "superior_id")
    private Long superiorId;

    @Embedded
    private Endereco endereco;

    @Column(length = 2000)
    private String observacao;

    protected PeriodoUnidade() {
    }

    PeriodoUnidade(UnidadeDefensoria unidade, LocalDate inicio, String motivo, Dados d) {
        if (inicio == null) {
            throw new RegraNegocioException("Informe a data de início.");
        }
        this.unidade = unidade;
        this.inicio = inicio;
        this.motivo = Textos.obrigatorio(motivo, 500, "O motivo");
        corrigir(d);
    }

    /** Corrige ou completa o que está neste período, sem mexer nas datas. O valor de antes fica na Auditoria. */
    public void corrigir(Dados d) {
        this.nome = d.nome();
        this.sigla = d.sigla();
        this.tipo = d.tipo();
        this.regionalId = d.regionalId();
        this.superiorId = d.superiorId();
        this.endereco = d.endereco();
        this.observacao = d.observacao();
    }

    void encerrar(LocalDate fim, String motivoFim) {
        this.fim = fim;
        this.motivoFim = motivoFim;
    }

    void reabrir() {
        this.fim = null;
        this.motivoFim = null;
    }

    public boolean valeEm(LocalDate data) {
        return !inicio.isAfter(data) && (fim == null || !fim.isBefore(data));
    }

    public Dados dados() {
        return new Dados(nome, sigla, tipo, regionalId, superiorId, endereco, observacao);
    }

    public LocalDate getInicio() { return inicio; }
    public LocalDate getFim() { return fim; }
    public String getMotivo() { return motivo; }
    public String getMotivoFim() { return motivoFim; }
    public String getNome() { return nome; }
    public String getSigla() { return sigla; }
    public String getTipo() { return tipo; }
    public Long getRegionalId() { return regionalId; }
    public Long getSuperiorId() { return superiorId; }
    public Endereco getEndereco() { return endereco; }
    public String getObservacao() { return observacao; }
}
