package br.gov.sp.defensoria.grp.comum;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Unidade Gestora (UG) da Defensoria, cadastrada no módulo Tabelas.
 * Cada UG diz em quais módulos pode ser escolhida (Receita, Orçamento, Contratos).
 */
@Entity
@Table(schema = "comum", name = "unidade_gestora")
public class UnidadeGestora extends EntidadeAuditavel {

    /** Módulos que usam a lista de UGs. */
    public enum UsoModulo { RECEITA, ORCAMENTO, CONTRATOS }

    @Column(nullable = false, unique = true, length = 20)
    private String codigo;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(length = 20)
    private String sigla;

    @Column(length = 14)
    private String cnpj;

    @Column(nullable = false)
    private boolean ativa = true;

    @Column(name = "usa_receita", nullable = false)
    private boolean usaReceita = true;

    @Column(name = "usa_orcamento", nullable = false)
    private boolean usaOrcamento = true;

    @Column(name = "usa_contratos", nullable = false)
    private boolean usaContratos = true;

    /** Código do município na lista "Municípios e Entidades" do Audesp (TCE-SP). */
    @Column(name = "audesp_municipio")
    private Integer audespMunicipio;

    /** Código da entidade na lista "Municípios e Entidades" do Audesp (TCE-SP). */
    @Column(name = "audesp_entidade")
    private Integer audespEntidade;

    protected UnidadeGestora() {
    }

    public UnidadeGestora(String codigo, String nome) {
        this.codigo = codigo;
        this.nome = nome;
    }

    /** Altera os dados que podem mudar depois do cadastro (o código não muda). */
    public void alterar(String nome, String sigla, String cnpj, boolean ativa,
            boolean usaReceita, boolean usaOrcamento, boolean usaContratos) {
        this.nome = nome;
        this.sigla = sigla;
        this.cnpj = cnpj;
        this.ativa = ativa;
        this.usaReceita = usaReceita;
        this.usaOrcamento = usaOrcamento;
        this.usaContratos = usaContratos;
    }

    /** Códigos do Audesp, usados no cabeçalho dos arquivos enviados ao TCE-SP. */
    public void definirAudesp(Integer municipio, Integer entidade) {
        this.audespMunicipio = municipio;
        this.audespEntidade = entidade;
    }

    /** Pode ser escolhida em novos registros do módulo: ativa e marcada para ele. */
    public boolean disponivelEm(UsoModulo modulo) {
        if (!ativa) {
            return false;
        }
        return switch (modulo) {
            case RECEITA -> usaReceita;
            case ORCAMENTO -> usaOrcamento;
            case CONTRATOS -> usaContratos;
        };
    }

    public String getCodigo() {
        return codigo;
    }

    public String getNome() {
        return nome;
    }

    public String getSigla() {
        return sigla;
    }

    public String getCnpj() {
        return cnpj;
    }

    public boolean isAtiva() {
        return ativa;
    }

    public boolean isUsaReceita() {
        return usaReceita;
    }

    public boolean isUsaOrcamento() {
        return usaOrcamento;
    }

    public boolean isUsaContratos() {
        return usaContratos;
    }

    public Integer getAudespMunicipio() {
        return audespMunicipio;
    }

    public Integer getAudespEntidade() {
        return audespEntidade;
    }
}
