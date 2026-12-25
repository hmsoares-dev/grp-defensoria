package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Despesa sem contrato (tela "Despesa sem contrato" do sistema atual): compras e pagamentos feitos
 * por processo administrativo, sem contrato assinado. Tem fornecedores, centros de custo, anexos e
 * a mesma execução financeira do contrato, mas sem vigência nem teto de valor.
 */
@Entity
@Table(schema = "contratos", name = "despesa_sem_contrato")
public class DespesaSemContrato extends EntidadeAuditavel implements ProcessoFinanceiro {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_gestora_id")
    private UnidadeGestora unidadeGestora;

    @Column(name = "processo_administrativo", nullable = false, length = 30)
    private String processoAdministrativo;

    @Column(name = "processo_pagamento", length = 30)
    private String processoPagamento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoDespesa situacao;

    @Column(nullable = false, length = 2000)
    private String objeto;

    @Column(length = 2000)
    private String justificativa;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classificacao_id")
    private ItemApoio classificacao;

    @ManyToMany
    @JoinTable(schema = "contratos", name = "despesa_fornecedor",
            joinColumns = @JoinColumn(name = "despesa_id"), inverseJoinColumns = @JoinColumn(name = "fornecedor_id"))
    private Set<Fornecedor> fornecedores = new LinkedHashSet<>();

    @ManyToMany
    @JoinTable(schema = "contratos", name = "despesa_centro_custo",
            joinColumns = @JoinColumn(name = "despesa_id"), inverseJoinColumns = @JoinColumn(name = "centro_custo_id"))
    private Set<ItemApoio> centrosCusto = new LinkedHashSet<>();

    public record Dados(UnidadeGestora unidadeGestora, String processoAdministrativo, String processoPagamento,
                        SituacaoDespesa situacao, String objeto, String justificativa, ItemApoio classificacao,
                        Collection<Fornecedor> fornecedores, Collection<ItemApoio> centrosCusto) {
    }

    protected DespesaSemContrato() {
    }

    public DespesaSemContrato(Dados d) {
        definir(d);
    }

    public void alterar(Dados d) {
        definir(d);
    }

    private void definir(Dados d) {
        if (d.fornecedores() == null || d.fornecedores().isEmpty()) {
            throw new RegraNegocioException("Informe ao menos um fornecedor.");
        }
        if (d.classificacao() != null) {
            d.classificacao().exigirTipo(TipoItemApoio.CLASSIFICACAO);
        }
        if (d.centrosCusto() != null) {
            d.centrosCusto().forEach(c -> c.exigirTipo(TipoItemApoio.CENTRO_CUSTO));
        }
        this.unidadeGestora = d.unidadeGestora();
        this.processoAdministrativo = d.processoAdministrativo().trim();
        this.processoPagamento = Fornecedor.vazioComoNulo(d.processoPagamento());
        this.situacao = d.situacao();
        this.objeto = d.objeto().trim();
        this.justificativa = Fornecedor.vazioComoNulo(d.justificativa());
        this.classificacao = d.classificacao();
        this.fornecedores.clear();
        this.fornecedores.addAll(d.fornecedores());
        this.centrosCusto.clear();
        if (d.centrosCusto() != null) {
            this.centrosCusto.addAll(d.centrosCusto());
        }
    }

    @Override
    public void exigirAbertoParaEmpenho() {
        if (situacao == SituacaoDespesa.ENCERRADA) {
            String recusa = "Despesa encerrada não recebe empenho.";
            Liberacao.exigir(Trava.CONTRATO_ENCERRADO, Area.DESPESAS, recusa, recusa);
        }
    }

    @Override
    public BigDecimal limiteEmpenho() {
        return null;
    }

    @Override
    public String descricao() {
        return "despesa do processo " + processoAdministrativo;
    }

    @Override
    public UnidadeGestora getUnidadeGestora() { return unidadeGestora; }
    @Override
    public String getProcessoAdministrativo() { return processoAdministrativo; }
    public String getProcessoPagamento() { return processoPagamento; }
    public SituacaoDespesa getSituacao() { return situacao; }
    public String getObjeto() { return objeto; }
    public String getJustificativa() { return justificativa; }
    public ItemApoio getClassificacao() { return classificacao; }
    @Override
    public Set<Fornecedor> getFornecedores() { return fornecedores; }
    public Set<ItemApoio> getCentrosCusto() { return centrosCusto; }
}
