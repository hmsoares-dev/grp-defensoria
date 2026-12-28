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

/**
 * Gestor ou fiscal designado para um contrato, com o período da designação (início e fim): assim fica o
 * histórico de quem respondeu pelo contrato em cada época.
 */
@Entity
@Table(schema = "contratos", name = "responsavel")
public class Responsavel extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contrato_id", updatable = false)
    private Contrato contrato;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private PapelResponsavel papel;

    @Column(nullable = false)
    private boolean substituto;

    @Column(name = "ato_designacao", length = 100)
    private String atoDesignacao;

    @Column(name = "data_inicio")
    private LocalDate dataInicio;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(length = 50)
    private String identificacao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "centro_custo_id")
    private ItemApoio centroCusto;

    /** Unidade da Defensoria em que o servidor trabalha. */
    @Column(name = "unidade_id")
    private Long unidadeId;

    @Column(name = "data_publicacao")
    private LocalDate dataPublicacao;

    @Column(name = "data_fim")
    private LocalDate dataFim;

    public record Dados(PapelResponsavel papel, boolean substituto, String nome, String identificacao,
                        ItemApoio centroCusto, Long unidadeId, String atoDesignacao, LocalDate dataInicio, LocalDate dataPublicacao,
                        LocalDate dataFim) {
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
        if (d.dataInicio() != null && d.dataFim() != null && d.dataFim().isBefore(d.dataInicio())) {
            throw new RegraNegocioException("O fim da designação não pode ser anterior ao início.");
        }
        if (d.dataInicio() != null && d.dataInicio().isAfter(contrato.getDataFinalAtual())) {
            throw new RegraNegocioException("A designação não pode começar depois do fim da vigência do contrato.");
        }
        this.papel = d.papel();
        this.substituto = d.substituto();
        this.atoDesignacao = Fornecedor.vazioComoNulo(d.atoDesignacao());
        this.dataInicio = d.dataInicio();
        this.nome = d.nome().trim();
        this.identificacao = Fornecedor.vazioComoNulo(d.identificacao());
        this.centroCusto = d.centroCusto() == null ? null : d.centroCusto().exigirTipo(TipoItemApoio.CENTRO_CUSTO);
        this.unidadeId = d.unidadeId();
        this.dataPublicacao = d.dataPublicacao();
        this.dataFim = d.dataFim();
    }

    /** Designado na data: início vazio ou até a data, e sem fim ou com fim a partir da data. */
    public boolean vigenteEm(LocalDate data) {
        return (dataInicio == null || !dataInicio.isAfter(data)) && (dataFim == null || !dataFim.isBefore(data));
    }

    /** Designado em algum dia do período. */
    public boolean vigenteEntre(LocalDate de, LocalDate ate) {
        return (dataInicio == null || !dataInicio.isAfter(ate)) && (dataFim == null || !dataFim.isBefore(de));
    }

    /** O período desta designação cruza o de outra. */
    public boolean cruzaCom(Responsavel outra) {
        LocalDate fimEsta = dataFim == null ? LocalDate.MAX : dataFim;
        LocalDate fimOutra = outra.dataFim == null ? LocalDate.MAX : outra.dataFim;
        LocalDate inicioEsta = dataInicio == null ? LocalDate.MIN : dataInicio;
        LocalDate inicioOutra = outra.dataInicio == null ? LocalDate.MIN : outra.dataInicio;
        return !inicioEsta.isAfter(fimOutra) && !inicioOutra.isAfter(fimEsta);
    }

    /** "Fiscal técnico (substituto)". */
    public String descricaoPapel() {
        return papel.nome() + (substituto ? " (substituto)" : "");
    }

    public Contrato getContrato() { return contrato; }
    public boolean isSubstituto() { return substituto; }
    public String getAtoDesignacao() { return atoDesignacao; }
    public LocalDate getDataInicio() { return dataInicio; }
    public PapelResponsavel getPapel() { return papel; }
    public String getNome() { return nome; }
    public String getIdentificacao() { return identificacao; }
    public ItemApoio getCentroCusto() { return centroCusto; }
    public Long getUnidadeId() { return unidadeId; }
    public LocalDate getDataPublicacao() { return dataPublicacao; }
    public LocalDate getDataFim() { return dataFim; }
}
