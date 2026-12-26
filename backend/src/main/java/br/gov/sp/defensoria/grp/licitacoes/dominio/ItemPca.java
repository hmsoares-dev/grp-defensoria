package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoPncpItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Item do PCA, com os campos que o PNCP pede (Manual de Integração, 9.1 e 9.8). */
@Entity
@Table(schema = "licitacoes", name = "pca_item")
public class ItemPca extends EntidadeAuditavel {

    public record Dados(Integer categoriaPca, Integer catalogo, TipoItem tipo, String classificacaoSuperiorCodigo,
                        String classificacaoSuperiorNome, String pdmCodigo, String pdmDescricao, String codigoItem,
                        String descricao, String unidadeFornecimento, BigDecimal quantidade,
                        BigDecimal valorUnitario, BigDecimal valorOrcamentoExercicio, LocalDate dataDesejada,
                        String unidadeRequisitante, String grupoContratacaoCodigo, String grupoContratacaoNome,
                        String justificativa) {
        public Dados comPdm(String codigo, String nome) {
            return new Dados(categoriaPca, catalogo, tipo, classificacaoSuperiorCodigo, classificacaoSuperiorNome, codigo, nome,
                    codigoItem, descricao, unidadeFornecimento, quantidade, valorUnitario, valorOrcamentoExercicio,
                    dataDesejada, unidadeRequisitante, grupoContratacaoCodigo, grupoContratacaoNome, justificativa);
        }

        public Dados comClasse(String codigo) {
            return new Dados(categoriaPca, catalogo, tipo, codigo, classificacaoSuperiorNome, pdmCodigo, pdmDescricao,
                    codigoItem, descricao, unidadeFornecimento, quantidade, valorUnitario, valorOrcamentoExercicio,
                    dataDesejada, unidadeRequisitante, grupoContratacaoCodigo, grupoContratacaoNome, justificativa);
        }
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pca_id")
    private Pca pca;

    @Column(name = "numero_item", nullable = false)
    private int numeroItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "demanda_id")
    private Demanda demanda;

    @Column(name = "categoria_pca", nullable = false)
    private int categoriaPca;

    @Column(nullable = false)
    private int catalogo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoItem tipo;

    @Column(name = "classificacao_superior_codigo", length = 100)
    private String classificacaoSuperiorCodigo;

    @Column(name = "classificacao_superior_nome", length = 255)
    private String classificacaoSuperiorNome;

    @Column(name = "pdm_codigo", length = 100)
    private String pdmCodigo;

    @Column(name = "pdm_descricao", length = 255)
    private String pdmDescricao;

    @Column(name = "codigo_item", length = 100)
    private String codigoItem;

    @Column(length = 2048)
    private String descricao;

    @Column(name = "unidade_fornecimento", nullable = false, length = 255)
    private String unidadeFornecimento;

    @Column(nullable = false, precision = 17, scale = 4)
    private BigDecimal quantidade;

    @Column(name = "valor_unitario", nullable = false, precision = 17, scale = 4)
    private BigDecimal valorUnitario;

    @Column(name = "valor_total", nullable = false, precision = 17, scale = 4)
    private BigDecimal valorTotal;

    @Column(name = "valor_orcamento_exercicio", nullable = false, precision = 17, scale = 4)
    private BigDecimal valorOrcamentoExercicio;

    @Column(name = "data_desejada", nullable = false)
    private LocalDate dataDesejada;

    @Column(name = "unidade_requisitante", length = 255)
    private String unidadeRequisitante;

    @Column(name = "grupo_contratacao_codigo", length = 100)
    private String grupoContratacaoCodigo;

    @Column(name = "grupo_contratacao_nome", length = 255)
    private String grupoContratacaoNome;

    @Column(nullable = false)
    private boolean excluido;

    @Column(name = "justificativa_alteracao", length = 255)
    private String justificativaAlteracao;

    @Enumerated(EnumType.STRING)
    @Column(name = "pncp_situacao", nullable = false, length = 20)
    private SituacaoPncpItem pncpSituacao = SituacaoPncpItem.NAO_ENVIADO;

    protected ItemPca() {
    }

    public ItemPca(Pca pca, int numeroItem, Demanda demanda) {
        this.pca = pca;
        this.numeroItem = numeroItem;
        this.demanda = demanda;
    }

    public void alterar(Dados d) {
        if (excluido) {
            throw new RegraNegocioException("O item " + numeroItem + " foi excluído do plano.");
        }
        boolean jaPublicado = pncpSituacao == SituacaoPncpItem.ENVIADO || pncpSituacao == SituacaoPncpItem.ALTERADO;
        String justificativa = Textos.opcional(d.justificativa(), 255, "A justificativa da alteração");
        if (jaPublicado && justificativa == null) {
            throw new RegraNegocioException("O item já está publicado no PNCP: informe a justificativa da alteração.");
        }
        this.categoriaPca = Textos.exigir(d.categoriaPca(), "A categoria do item");
        this.catalogo = d.catalogo() == null ? 1 : d.catalogo();
        this.tipo = Textos.exigir(d.tipo(), "Material ou serviço");
        this.classificacaoSuperiorCodigo = Textos.opcional(d.classificacaoSuperiorCodigo(), 100,
                "O código da classe (material) ou grupo (serviço)");
        this.classificacaoSuperiorNome = Textos.opcional(d.classificacaoSuperiorNome(), 255,
                "O nome da classe ou grupo");
        this.pdmCodigo = Textos.opcional(d.pdmCodigo(), 100, "O código do PDM");
        this.pdmDescricao = Textos.opcional(d.pdmDescricao(), 255, "A descrição do PDM");
        this.codigoItem = Textos.opcional(d.codigoItem(), 100, "O código do item no catálogo");
        this.descricao = Textos.opcional(d.descricao(), 2048, "A descrição do item");
        String unidade = Textos.opcional(d.unidadeFornecimento(), 255, "A unidade de fornecimento");
        this.unidadeFornecimento = unidade == null ? ItemDemanda.UNIDADE_PADRAO : unidade;
        this.quantidade = Textos.naoNegativo(d.quantidade(), "A quantidade");
        this.valorUnitario = Textos.naoNegativo(d.valorUnitario(), "O valor unitário");
        this.valorTotal = quantidade.multiply(valorUnitario).setScale(4, RoundingMode.HALF_UP);
        this.valorOrcamentoExercicio = d.valorOrcamentoExercicio() == null ? valorTotal
                : Textos.naoNegativo(d.valorOrcamentoExercicio(), "O valor previsto para o exercício");
        if (valorOrcamentoExercicio.compareTo(valorTotal) > 0) {
            throw new RegraNegocioException("O valor previsto para o exercício não pode passar do valor total do item.");
        }
        this.dataDesejada = Textos.exigir(d.dataDesejada(), "A data da conclusão da contratação");
        if (dataDesejada.getYear() != pca.getAno()) {
            throw new RegraNegocioException("A data da conclusão da contratação deve ser dentro de " + pca.getAno() + ", o ano do PCA.");
        }
        this.unidadeRequisitante = Textos.opcional(d.unidadeRequisitante(), 255, "A área requisitante");
        this.grupoContratacaoCodigo = Textos.opcional(d.grupoContratacaoCodigo(), 100, "O código da contratação futura");
        this.grupoContratacaoNome = Textos.opcional(d.grupoContratacaoNome(), 255, "O nome da contratação futura");
        if (jaPublicado) {
            this.justificativaAlteracao = justificativa;
            this.pncpSituacao = SituacaoPncpItem.ALTERADO;
        }
    }

    /** O que falta para o PNCP aceitar o item: classe do material ou grupo do serviço, com código e nome. */
    public List<String> pendencias() {
        if (excluido) {
            return List.of();
        }
        String qual = tipo == TipoItem.MATERIAL ? "da classe" : "do grupo";
        List<String> faltas = new ArrayList<>();
        if (classificacaoSuperiorCodigo == null) {
            faltas.add("falta o código " + qual);
        }
        if (classificacaoSuperiorNome == null) {
            faltas.add("falta o nome " + qual);
        }
        return faltas;
    }

    /** Como chamar o item nas telas e no processo de contratação: a descrição ou, sem ela, o PDM ou a classe. */
    public String titulo() {
        if (descricao != null) {
            return descricao;
        }
        return pdmDescricao != null ? pdmDescricao : classificacaoSuperiorNome != null ? classificacaoSuperiorNome
                : "Item " + numeroItem;
    }

    /** Muda só o número de item que o PNCP ainda não conhece. */
    public void renumerar(int numero) {
        if (pncpSituacao != SituacaoPncpItem.NAO_ENVIADO) {
            throw new IllegalStateException("Item " + numeroItem + " já publicado não muda de número.");
        }
        this.numeroItem = numero;
    }

    /** Retira o item do plano; já publicado, fica marcado para excluir no PNCP com a justificativa. */
    public void excluir(String justificativa) {
        if (excluido) {
            throw new RegraNegocioException("O item " + numeroItem + " já foi excluído.");
        }
        this.justificativaAlteracao = Textos.obrigatorio(justificativa, 255, "A justificativa da exclusão");
        this.excluido = true;
    }

    public boolean precisaEnviar() {
        return excluido ? pncpSituacao == SituacaoPncpItem.ENVIADO || pncpSituacao == SituacaoPncpItem.ALTERADO
                : pncpSituacao != SituacaoPncpItem.ENVIADO;
    }

    public void enviadoAoPncp() {
        this.pncpSituacao = excluido ? SituacaoPncpItem.EXCLUIDO : SituacaoPncpItem.ENVIADO;
    }

    /** O plano não está mais no PNCP: o item volta a ser inédito para ele. */
    public void retiradoDoPncp() {
        this.pncpSituacao = SituacaoPncpItem.NAO_ENVIADO;
    }

    public Pca getPca() {
        return pca;
    }

    public int getNumeroItem() {
        return numeroItem;
    }

    public Demanda getDemanda() {
        return demanda;
    }

    public int getCategoriaPca() {
        return categoriaPca;
    }

    public int getCatalogo() {
        return catalogo;
    }

    public TipoItem getTipo() {
        return tipo;
    }

    public String getClassificacaoSuperiorCodigo() {
        return classificacaoSuperiorCodigo;
    }

    public String getClassificacaoSuperiorNome() {
        return classificacaoSuperiorNome;
    }

    public String getPdmCodigo() {
        return pdmCodigo;
    }

    public String getPdmDescricao() {
        return pdmDescricao;
    }

    public String getCodigoItem() {
        return codigoItem;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getUnidadeFornecimento() {
        return unidadeFornecimento;
    }

    public BigDecimal getQuantidade() {
        return quantidade;
    }

    public BigDecimal getValorUnitario() {
        return valorUnitario;
    }

    public BigDecimal getValorTotal() {
        return valorTotal;
    }

    public BigDecimal getValorOrcamentoExercicio() {
        return valorOrcamentoExercicio;
    }

    public LocalDate getDataDesejada() {
        return dataDesejada;
    }

    public String getUnidadeRequisitante() {
        return unidadeRequisitante;
    }

    public String getGrupoContratacaoCodigo() {
        return grupoContratacaoCodigo;
    }

    public String getGrupoContratacaoNome() {
        return grupoContratacaoNome;
    }

    public boolean isExcluido() {
        return excluido;
    }

    public String getJustificativaAlteracao() {
        return justificativaAlteracao;
    }

    public SituacaoPncpItem getPncpSituacao() {
        return pncpSituacao;
    }
}
