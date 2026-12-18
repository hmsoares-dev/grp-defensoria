package br.gov.sp.defensoria.grp.tabelas.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Conta do plano de contas (tela "Conta" do sistema atual). */
@Entity
@Table(schema = "tabelas", name = "conta")
public class Conta extends EntidadeAuditavel {

    @Column(nullable = false, unique = true, updatable = false, length = 30)
    private String codigo;

    @Column(nullable = false, length = 300)
    private String descricao;

    @Column(name = "natureza_despesa_id")
    private Long naturezaDespesaId;

    @Column(name = "tipo_conta_id", nullable = false)
    private Long tipoContaId;

    @Column(name = "conta_substituida_id")
    private Long contaSubstituidaId;

    @Column(nullable = false)
    private LocalDate inicio;

    @Column(nullable = false)
    private boolean ativa = true;

    @Column(length = 1000)
    private String observacao;

    protected Conta() {
    }

    public Conta(String codigo) {
        this.codigo = codigo;
    }

    public record Dados(String descricao, Long naturezaDespesaId, Long tipoContaId, Long contaSubstituidaId,
                        LocalDate inicio, boolean ativa, String observacao) {
    }

    public void alterar(Dados d) {
        this.descricao = d.descricao();
        this.naturezaDespesaId = d.naturezaDespesaId();
        this.tipoContaId = d.tipoContaId();
        this.contaSubstituidaId = d.contaSubstituidaId();
        this.inicio = d.inicio();
        this.ativa = d.ativa();
        this.observacao = d.observacao();
    }

    public String getCodigo() { return codigo; }
    public String getDescricao() { return descricao; }
    public Long getNaturezaDespesaId() { return naturezaDespesaId; }
    public Long getTipoContaId() { return tipoContaId; }
    public Long getContaSubstituidaId() { return contaSubstituidaId; }
    public LocalDate getInicio() { return inicio; }
    public boolean isAtiva() { return ativa; }
    public String getObservacao() { return observacao; }
}
