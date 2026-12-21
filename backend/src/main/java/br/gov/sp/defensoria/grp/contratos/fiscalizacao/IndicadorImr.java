package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Indicador do Instrumento de Medição de Resultado (IMR) / Acordo de Nível de Serviço (ANS) do contrato:
 * meta, forma de aferição e faixas que ligam o resultado medido no mês ao percentual de glosa da fatura.
 */
@Entity
@Table(schema = "contratos", name = "indicador_imr")
public class IndicadorImr extends EntidadeAuditavel {

    /** Faixa do indicador: resultado de (inclusive) até (inclusive); vazio = sem limite. */
    @Embeddable
    public record Faixa(@Column(name = "resultado_de", precision = 15, scale = 4) BigDecimal de,
                        @Column(name = "resultado_ate", precision = 15, scale = 4) BigDecimal ate,
                        @Column(name = "percentual_glosa", nullable = false, precision = 7, scale = 4)
                        BigDecimal percentualGlosa) {

        boolean contem(BigDecimal resultado) {
            return (de == null || resultado.compareTo(de) >= 0) && (ate == null || resultado.compareTo(ate) <= 0);
        }
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contrato_id", updatable = false)
    private Contrato contrato;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(length = 1000)
    private String finalidade;

    @Column(nullable = false, length = 500)
    private String meta;

    @Column(name = "forma_afericao", length = 1000)
    private String formaAfericao;

    @Column(name = "unidade_medida", length = 30)
    private String unidadeMedida;

    @Column(nullable = false)
    private boolean ativo = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(schema = "contratos", name = "faixa_indicador", joinColumns = @JoinColumn(name = "indicador_id"))
    @OrderColumn(name = "ordem")
    private List<Faixa> faixas = new ArrayList<>();

    public record Dados(String nome, String finalidade, String meta, String formaAfericao, String unidadeMedida,
                        boolean ativo, List<Faixa> faixas) {
    }

    protected IndicadorImr() {
    }

    IndicadorImr(Contrato contrato, Dados d) {
        this.contrato = contrato;
        definir(d);
    }

    void alterar(Dados d) {
        definir(d);
    }

    private void definir(Dados d) {
        if (d.faixas() == null || d.faixas().isEmpty()) {
            throw new RegraNegocioException("Informe ao menos uma faixa de resultado e o percentual de glosa.");
        }
        for (Faixa f : d.faixas()) {
            if (f.de() == null && f.ate() == null && d.faixas().size() > 1) {
                throw new RegraNegocioException("Cada faixa precisa de um limite (de ou até), salvo se for a única.");
            }
            if (f.de() != null && f.ate() != null && f.de().compareTo(f.ate()) > 0) {
                throw new RegraNegocioException("Em uma das faixas o \"de\" é maior que o \"até\".");
            }
        }
        for (int i = 0; i < d.faixas().size(); i++) {
            for (int j = i + 1; j < d.faixas().size(); j++) {
                if (cruzam(d.faixas().get(i), d.faixas().get(j))) {
                    throw new RegraNegocioException("As faixas " + (i + 1) + " e " + (j + 1)
                            + " se sobrepõem: um mesmo resultado cairia nas duas.");
                }
            }
        }
        this.nome = d.nome().trim();
        this.finalidade = vazio(d.finalidade());
        this.meta = d.meta().trim();
        this.formaAfericao = vazio(d.formaAfericao());
        this.unidadeMedida = vazio(d.unidadeMedida());
        this.ativo = d.ativo();
        this.faixas.clear();
        this.faixas.addAll(d.faixas());
    }

    private static boolean cruzam(Faixa a, Faixa b) {
        boolean aAntesDeB = a.ate() != null && b.de() != null && a.ate().compareTo(b.de()) < 0;
        boolean bAntesDeA = b.ate() != null && a.de() != null && b.ate().compareTo(a.de()) < 0;
        return !aAntesDeB && !bAntesDeA;
    }

    private static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** Percentual de glosa para o resultado medido. */
    BigDecimal glosaPara(BigDecimal resultado) {
        Optional<Faixa> faixa = faixas.stream().filter(f -> f.contem(resultado)).findFirst();
        return faixa.map(Faixa::percentualGlosa).orElseThrow(() -> new RegraNegocioException(
                "O resultado " + resultado.stripTrailingZeros().toPlainString().replace('.', ',')
                        + " do indicador \"" + nome + "\" não cai em nenhuma faixa. Confira o resultado ou as faixas do indicador."));
    }

    public Contrato getContrato() { return contrato; }
    public String getNome() { return nome; }
    public String getFinalidade() { return finalidade; }
    public String getMeta() { return meta; }
    public String getFormaAfericao() { return formaAfericao; }
    public String getUnidadeMedida() { return unidadeMedida; }
    public boolean isAtivo() { return ativo; }
    public List<Faixa> getFaixas() { return List.copyOf(faixas); }
}
