package br.gov.sp.defensoria.grp.orcamento.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Item de uma tabela de classificação da despesa (ex.: subfunção 092, natureza 3.3.90.39). */
@Entity
@Table(schema = "orcamento", name = "classificacao_despesa")
public class ClassificacaoDespesa extends EntidadeAuditavel {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private TipoClassificacaoDespesa tipo;

    @Column(nullable = false, updatable = false, length = 20)
    private String codigo;

    @Column(nullable = false, length = 300)
    private String descricao;

    @Column(nullable = false)
    private boolean ativa = true;

    protected ClassificacaoDespesa() {
    }

    public ClassificacaoDespesa(TipoClassificacaoDespesa tipo, String codigo, String descricao) {
        this.tipo = tipo;
        this.codigo = codigo;
        this.descricao = descricao;
    }

    /** Corrige a descrição (ex.: na importação da LOA, com o texto da lei). */
    public void alterarDescricao(String nova) {
        if (nova == null || nova.isBlank()) {
            throw new br.gov.sp.defensoria.grp.comum.RegraNegocioException("Informe a descrição.");
        }
        this.descricao = nova.trim();
    }

    public TipoClassificacaoDespesa getTipo() { return tipo; }
    public String getCodigo() { return codigo; }
    public String getDescricao() { return descricao; }
    public boolean isAtiva() { return ativa; }
}
