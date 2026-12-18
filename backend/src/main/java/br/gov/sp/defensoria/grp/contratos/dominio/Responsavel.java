package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Gestor ou fiscal de um contrato (aba "Gestor/Fiscal"). */
@Entity
@Table(schema = "contratos", name = "responsavel")
public class Responsavel extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contrato_id", updatable = false)
    private Contrato contrato;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PapelResponsavel papel;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(length = 50)
    private String identificacao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "centro_custo_id")
    private ItemApoio centroCusto;

    @Column(name = "data_publicacao")
    private LocalDate dataPublicacao;

    @Column(name = "data_fim")
    private LocalDate dataFim;

    public record Dados(PapelResponsavel papel, String nome, String identificacao, ItemApoio centroCusto,
                        LocalDate dataPublicacao, LocalDate dataFim) {
    }

    protected Responsavel() {
    }

    public Responsavel(Contrato contrato, Dados d) {
        this.contrato = contrato;
        definir(d);
    }

    public void alterar(Dados d) {
        definir(d);
    }

    private void definir(Dados d) {
        if (d.dataPublicacao() != null && d.dataFim() != null && d.dataFim().isBefore(d.dataPublicacao())) {
            throw new RegraNegocioException("A data final não pode ser anterior à publicação no DOE.");
        }
        this.papel = d.papel();
        this.nome = d.nome().trim();
        this.identificacao = Fornecedor.vazioComoNulo(d.identificacao());
        this.centroCusto = d.centroCusto() == null ? null : d.centroCusto().exigirTipo(TipoItemApoio.CENTRO_CUSTO);
        this.dataPublicacao = d.dataPublicacao();
        this.dataFim = d.dataFim();
    }

    public Contrato getContrato() { return contrato; }
    public PapelResponsavel getPapel() { return papel; }
    public String getNome() { return nome; }
    public String getIdentificacao() { return identificacao; }
    public ItemApoio getCentroCusto() { return centroCusto; }
    public LocalDate getDataPublicacao() { return dataPublicacao; }
    public LocalDate getDataFim() { return dataFim; }
}
